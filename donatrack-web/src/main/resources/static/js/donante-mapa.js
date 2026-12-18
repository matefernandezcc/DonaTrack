/**
 * DonaTrack — Mapa de Camiones en Ruta para el Donante
 * Consume GET /api/donante/mapa-camiones asincrónicamente.
 * Muestra una donación seleccionada a la vez con marcador pulsante.
 */
(function () {
  'use strict';

  var mapInstance = null;
  var markersGroup = null;
  var mapaDonanteInicializado = false;
  var movilesCargados = [];
  var selectedDonacionId = null;
  var animacionTimer = null;
  var animacionToken = 0;

  // Coordenadas reales de depósito de partida (UTN Medrano / Caballito)
  var DEPOSITO_CENTRAL = [-34.5986, -58.4201];
  var DEPOSITO_ALT = [-34.6181, -58.4333];

  function detenerAnimacionRuta() {
    animacionToken++;
    if (animacionTimer) {
      clearInterval(animacionTimer);
      animacionTimer = null;
    }
  }

  function calcularOrigenDeposito(destLat, destLng) {
    var dLat = Math.abs(destLat - DEPOSITO_CENTRAL[0]);
    var dLng = Math.abs(destLng - DEPOSITO_CENTRAL[1]);
    return (dLat + dLng) < 0.004 ? DEPOSITO_ALT : DEPOSITO_CENTRAL;
  }

  function interpolarRutaFallback(orig, dest, pasos) {
    var pts = [];
    for (var i = 0; i <= pasos; i++) {
      var t = i / pasos;
      // Leve curvatura orgánica para simular avenidas si OSRM no responde
      var curve = Math.sin(t * Math.PI) * 0.0025;
      pts.push([
        orig[0] + (dest[0] - orig[0]) * t + curve,
        orig[1] + (dest[1] - orig[1]) * t - curve * 0.6
      ]);
    }
    return pts;
  }

  function obtenerRutaCallesOSRM(orig, dest) {
    var url = 'https://router.project-osrm.org/route/v1/driving/'
      + orig[1] + ',' + orig[0] + ';' + dest[1] + ',' + dest[0]
      + '?overview=full&geometries=geojson';
    var controller = (typeof AbortController !== 'undefined') ? new AbortController() : null;
    var timer = controller ? setTimeout(function () { controller.abort(); }, 3500) : null;
    return fetch(url, { signal: controller ? controller.signal : undefined })
      .then(function (r) {
        if (timer) clearTimeout(timer);
        if (!r.ok) throw new Error('OSRM ' + r.status);
        return r.json();
      })
      .then(function (json) {
        var coords = json && json.routes && json.routes[0] && json.routes[0].geometry && json.routes[0].geometry.coordinates;
        if (!Array.isArray(coords) || coords.length < 2) {
          throw new Error('OSRM sin geometria');
        }
        return coords.map(function (c) { return [c[1], c[0]]; });
      })
      .catch(function () {
        if (timer) clearTimeout(timer);
        return interpolarRutaFallback(orig, dest, 20);
      });
  }

  function initDonanteMapa() {
    var container = document.getElementById('mapa-donante-camiones');
    if (!container) return;

    var loadingEl = document.getElementById('mapa-donante-loading');
    var errorEl = document.getElementById('mapa-donante-error');
    var emptyEl = document.getElementById('mapa-donante-empty');
    var emptyTitleEl = document.getElementById('mapa-donante-empty-title');
    var emptyDescEl = document.getElementById('mapa-donante-empty-desc');
    var selectorEl = document.getElementById('mapa-donante-selector');
    var retryBtn = document.getElementById('mapa-donante-retry');

    if (retryBtn) {
      retryBtn.addEventListener('click', function () {
        cargarCamiones();
      });
    }

    if (selectorEl) {
      selectorEl.addEventListener('change', function () {
        if (selectorEl.value) {
          window.seleccionarDonacionEnMapa(selectorEl.value, false);
        }
      });
    }

    function mostrarEstado(estado, customTitle, customDesc) {
      if (loadingEl) loadingEl.style.display = (estado === 'loading') ? 'flex' : 'none';
      if (errorEl) errorEl.style.display = (estado === 'error') ? 'block' : 'none';
      if (emptyEl) emptyEl.style.display = (estado === 'empty') ? 'block' : 'none';
      if (emptyTitleEl && customTitle) emptyTitleEl.textContent = customTitle;
      if (emptyDescEl && customDesc) emptyDescEl.textContent = customDesc;
      if (container) {
        container.style.display = (estado === 'empty' || estado === 'error') ? 'none' : 'block';
        container.style.opacity = (estado === 'loading') ? '0.35' : '1';
      }
      if (retryBtn) {
        if (estado === 'loading') {
          retryBtn.setAttribute('disabled', 'disabled');
          retryBtn.style.opacity = '0.6';
          retryBtn.style.cursor = 'not-allowed';
        } else {
          retryBtn.removeAttribute('disabled');
          retryBtn.style.opacity = '1';
          retryBtn.style.cursor = 'pointer';
        }
      }
    }

    function asegurarMapa() {
      if (typeof L === 'undefined') {
        console.warn('Leaflet (L) no disponible aún para el mapa del donante.');
        return null;
      }
      if (!mapInstance) {
        mapInstance = L.map(container, {
          center: [-34.615, -58.425],
          zoom: 12,
          scrollWheelZoom: false
        });

        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
          attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
          maxZoom: 19
        }).addTo(mapInstance);

        markersGroup = L.featureGroup().addTo(mapInstance);
      }
      return mapInstance;
    }

    function escapeHtml(str) {
      if (!str) return '';
      return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
    }

    function crearIconoCamion() {
      return L.divIcon({
        className: 'dt-truck-leaflet-marker',
        html: '<div class="dt-truck-pulse" style="background: #0176d3; color: #ffffff; width: 36px; height: 36px; border-radius: 50%; display: flex; align-items: center; justify-content: center; border: 2.5px solid #ffffff; font-size: 16px;">🚚</div>',
        iconSize: [36, 36],
        iconAnchor: [18, 18],
        popupAnchor: [0, -18]
      });
    }

    function resaltarCardDonacion(donId) {
      var cards = document.querySelectorAll('.donacion-item-card');
      cards.forEach(function (card) {
        var cardId = (card.getAttribute('data-donacion-id') || '').toLowerCase();
        if (donId && cardId === donId.toLowerCase()) {
          card.classList.add('dt-donacion-selected');
        } else {
          card.classList.remove('dt-donacion-selected');
        }
      });
    }

    function renderizarMovilSeleccionado(donId) {
      detenerAnimacionRuta();
      if (!movilesCargados || movilesCargados.length === 0) {
        mostrarEstado(
          'empty',
          'No hay camiones en tránsito para tus donaciones',
          'Cuando tus donaciones sean asignadas y un móvil inicie la ruta logística, vas a ver aquí la patente, chofer y destino real.'
        );
        return;
      }

      var target = null;
      if (donId) {
        for (var i = 0; i < movilesCargados.length; i++) {
          if (String(movilesCargados[i].idDonacion).toLowerCase() === String(donId).toLowerCase()) {
            target = movilesCargados[i];
            break;
          }
        }
      }

      if (!target) {
        if (donId) {
          mostrarEstado(
            'empty',
            'Esta donación aún no tiene un camión asignado en ruta',
            'Cuando el administrador asigne una unidad de flota y chofer a esta donación, su ubicación aparecerá aquí.'
          );
          return;
        }
        target = movilesCargados[0];
      }

      selectedDonacionId = String(target.idDonacion);
      if (selectorEl) {
        selectorEl.value = selectedDonacionId;
      }
      resaltarCardDonacion(selectedDonacionId);

      mostrarEstado('ok');
      var map = asegurarMapa();
      if (!map) return;

      if (markersGroup) {
        markersGroup.clearLayers();
      }

      if (typeof target.lat !== 'number' || typeof target.lng !== 'number') {
        return;
      }

      var destLatLng = [target.lat, target.lng];
      var origLatLng = (typeof target.origenLat === 'number' && typeof target.origenLng === 'number')
        ? [target.origenLat, target.origenLng]
        : calcularOrigenDeposito(target.lat, target.lng);
      var origLabel = target.origenNombre || 'Depósito DonaTrack (Salida)';
      var mismaUbicacion = (Math.abs(destLatLng[0] - origLatLng[0]) + Math.abs(destLatLng[1] - origLatLng[1])) < 0.0015;
      var esEnTraslado = target.estado === 'EN_TRASLADO';
      var esEntregada = target.estado === 'ENTREGADA';
      var icono = crearIconoCamion();
      var badgeBg = esEntregada ? '#dcfce7' : (esEnTraslado ? '#ffedd5' : '#e0f2fe');
      var badgeColor = esEntregada ? '#166534' : (esEnTraslado ? '#c2410c' : '#0369a1');

      function construirPopup(estadoExtra) {
        return '' +
          '<div style="font-family: -apple-system, BlinkMacSystemFont, \'Segoe UI\', Roboto, sans-serif; font-size: 12px; line-height: 1.4; min-width: 225px; padding: 2px;">' +
            '<div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 6px; border-bottom: 1px solid #e2e8f0; padding-bottom: 4px;">' +
              '<strong style="color: #014486; font-size: 13px; font-family: monospace;">' + escapeHtml(target.codigoCorto || '#DT-DON') + '</strong>' +
              '<span style="background: ' + badgeBg + '; color: ' + badgeColor + '; padding: 2px 6px; border-radius: 4px; font-weight: 700; font-size: 10px;">' + escapeHtml(target.estado || 'PLANIFICADA') + '</span>' +
            '</div>' +
            '<p style="margin: 3px 0; color: #0f172a;"><strong>Camión:</strong> ' + escapeHtml(target.patenteCamion || 'Sin patente') + '</p>' +
            '<p style="margin: 3px 0; color: #0f172a;"><strong>Chofer:</strong> ' + escapeHtml(target.choferNombre || 'Chofer por asignar') + '</p>' +
            '<p style="margin: 3px 0; color: #475569;"><strong>Origen:</strong> ' + escapeHtml(origLabel) + '</p>' +
            '<p style="margin: 3px 0; color: #334155;"><strong>Destino:</strong> ' + escapeHtml(target.destinoComedor || 'Organización Beneficiaria') + '</p>' +
            (estadoExtra ? '<p style="margin: 5px 0 2px; color: #0369a1; font-weight: 700; font-size: 11px;">' + escapeHtml(estadoExtra) + '</p>' : '') +
            '<div style="margin-top: 6px; font-size: 11px; color: #64748b; display: flex; align-items: center; gap: 4px;">' +
              '<span>⏱</span>' +
              '<span>Fecha operativa: ' + escapeHtml(target.ultimaActualizacion || 'Programada') + '</span>' +
            '</div>' +
          '</div>';
      }

      if (esEntregada) {
        var deliveredIcon = L.divIcon({
          className: 'dt-truck-leaflet-marker',
          html: '<div style="background: #166534; color: #ffffff; width: 34px; height: 34px; border-radius: 50%; display: flex; align-items: center; justify-content: center; border: 2.5px solid #ffffff; font-size: 15px; font-weight: 800; box-shadow: 0 2px 8px rgba(22,101,52,0.35);">✓</div>',
          iconSize: [34, 34],
          iconAnchor: [17, 17],
          popupAnchor: [0, -17]
        });
        var mEntregado = L.marker(destLatLng, { icon: deliveredIcon }).bindPopup(construirPopup('Entregada y certificada en sede'));
        markersGroup.addLayer(mEntregado);
        map.setView(destLatLng, 14);
        setTimeout(function () {
          if (mapInstance) {
            mapInstance.invalidateSize();
            mEntregado.openPopup();
          }
        }, 220);
        return;
      }

      // Marcadores de Depósito origen y ONG destino + recorrido real por calles
      var origDot = L.circleMarker(origLatLng, {
        radius: 6, fillColor: '#0176d3', color: '#ffffff', weight: 2, fillOpacity: 0.95
      }).bindTooltip(origLabel, { direction: 'top' });
      var destDot = L.circleMarker(destLatLng, {
        radius: 7, fillColor: '#166534', color: '#ffffff', weight: 2, fillOpacity: 0.95
      }).bindTooltip('Destino: ' + (target.destinoComedor || 'ONG'), { direction: 'top' });
      markersGroup.addLayer(origDot);
      markersGroup.addLayer(destDot);

      var truckMarker = L.marker(origLatLng, { icon: icono }).bindPopup(
        construirPopup(esEnTraslado ? 'Iniciando recorrido hacia sede...' : 'Móvil asignado en origen · Aguardando inicio')
      );
      markersGroup.addLayer(truckMarker);

      if (mismaUbicacion) {
        truckMarker.setLatLng(destLatLng);
        truckMarker.setPopupContent(construirPopup(
          esEnTraslado ? 'En puerta de destino · Aguardando confirmación de recepción' : 'Móvil asignado en origen · Aguardando inicio'
        ));
        map.setView(destLatLng, 15);
        setTimeout(function () {
          if (mapInstance) {
            mapInstance.invalidateSize();
            truckMarker.openPopup();
          }
        }, 220);
        return;
      }

      var tokenActual = ++animacionToken;
      obtenerRutaCallesOSRM(origLatLng, destLatLng).then(function (routePts) {
        if (tokenActual !== animacionToken || !mapInstance || !markersGroup) return;

        var routeLine = L.polyline(routePts, {
          color: esEnTraslado ? '#ea580c' : '#0176d3',
          weight: 4,
          opacity: 0.78,
          dashArray: esEnTraslado ? '8, 6' : '4, 8'
        });
        markersGroup.addLayer(routeLine);

        var startIdx = esEnTraslado ? Math.min(routePts.length - 1, Math.max(1, Math.floor(routePts.length * 0.08))) : 0;
        truckMarker.setLatLng(routePts[startIdx]);

        map.fitBounds(routeLine.getBounds().pad(0.25), { maxZoom: 15 });
        setTimeout(function () {
          if (tokenActual === animacionToken && mapInstance) {
            mapInstance.invalidateSize();
            truckMarker.openPopup();
          }
        }, 220);

        if (esEnTraslado && routePts.length > 2) {
          var currentIdx = startIdx;
          // Avance pausado (~24 pasos x 4 s ≈ 1m36s) y al arribar se detiene esperando confirmación de la ONG
          var stepSize = Math.max(1, Math.floor((routePts.length - startIdx) / 24));
          animacionTimer = setInterval(function () {
            if (tokenActual !== animacionToken || !mapInstance) {
              detenerAnimacionRuta();
              return;
            }
            currentIdx = Math.min(routePts.length - 1, currentIdx + stepSize);
            truckMarker.setLatLng(routePts[currentIdx]);
            if (currentIdx >= routePts.length - 1) {
              truckMarker.setPopupContent(construirPopup('En puerta de destino · Aguardando confirmación de recepción'));
              detenerAnimacionRuta();
            } else {
              var pct = Math.min(99, Math.round((currentIdx / (routePts.length - 1)) * 100));
              truckMarker.setPopupContent(construirPopup('En recorrido · ' + pct + '% completado hacia destino'));
            }
          }, 4000);
        }
      });
    }

    function poblarSelector(data) {
      if (!selectorEl) return;
      selectorEl.innerHTML = '';
      if (!data || data.length === 0) {
        selectorEl.style.display = 'none';
        return;
      }
      data.forEach(function (m) {
        var opt = document.createElement('option');
        opt.value = String(m.idDonacion);
        opt.textContent = (m.codigoCorto || 'Donación') + ' · ' + (m.patenteCamion || 'Móvil') + ' (' + (m.estado || '') + ')';
        selectorEl.appendChild(opt);
      });
      selectorEl.style.display = 'inline-block';
    }

    function cargarCamiones() {
      mostrarEstado('loading');

      var controller = (typeof AbortController !== 'undefined') ? new AbortController() : null;
      var timeoutId = controller ? setTimeout(function () { controller.abort(); }, 7000) : null;

      fetch('/api/donante/mapa-camiones', {
        headers: { 'Accept': 'application/json' },
        signal: controller ? controller.signal : undefined
      })
        .then(function (res) {
          if (timeoutId) clearTimeout(timeoutId);
          if (!res.ok) {
            throw new Error('Respuesta no satisfactoria del servidor (' + res.status + ')');
          }
          return res.json();
        })
        .then(function (data) {
          movilesCargados = Array.isArray(data) ? data : [];
          poblarSelector(movilesCargados);

          if (movilesCargados.length === 0) {
            selectedDonacionId = null;
            renderizarMovilSeleccionado(null);
            return;
          }

          var existeSelected = selectedDonacionId && movilesCargados.some(function (m) {
            return String(m.idDonacion).toLowerCase() === String(selectedDonacionId).toLowerCase();
          });
          renderizarMovilSeleccionado(existeSelected ? selectedDonacionId : String(movilesCargados[0].idDonacion));
        })
        .catch(function (err) {
          if (timeoutId) clearTimeout(timeoutId);
          console.error('Error al cargar camiones en vivo del donante:', err);
          if (selectorEl) selectorEl.style.display = 'none';
          mostrarEstado('error');
        });
    }

    window.seleccionarDonacionEnMapa = function (donacionId, scrollAlMapa) {
      if (scrollAlMapa === undefined) scrollAlMapa = true;
      selectedDonacionId = donacionId ? String(donacionId) : null;
      resaltarCardDonacion(selectedDonacionId);
      renderizarMovilSeleccionado(selectedDonacionId);
      if (scrollAlMapa) {
        var cardMapa = document.getElementById('card-mapa-donante');
        if (cardMapa && typeof cardMapa.scrollIntoView === 'function') {
          cardMapa.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      }
    };

    // Lazy Mounting idempotente del Mapa de Camiones
    window.inicializarOMostrarMapaDonante = function () {
      var panel = document.getElementById('tab-panel-seguimiento');
      if (!panel || panel.style.display === 'none') {
        return;
      }
      if (!mapaDonanteInicializado) {
        mapaDonanteInicializado = true;
        asegurarMapa();
        cargarCamiones();
      } else {
        setTimeout(function () {
          if (mapInstance) mapInstance.invalidateSize();
        }, 100);
      }
    };

    window.refrescarMapaDonante = window.inicializarOMostrarMapaDonante;
  }

  function autoInitSiVisible() {
    initDonanteMapa();
    var panel = document.getElementById('tab-panel-seguimiento');
    var tabParam = new URLSearchParams(window.location.search).get('tab');
    if ((panel && panel.style.display !== 'none') || tabParam === 'seguimiento') {
      if (typeof window.inicializarOMostrarMapaDonante === 'function') {
        window.inicializarOMostrarMapaDonante();
      }
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', autoInitSiVisible);
  } else {
    autoInitSiVisible();
  }
})();
