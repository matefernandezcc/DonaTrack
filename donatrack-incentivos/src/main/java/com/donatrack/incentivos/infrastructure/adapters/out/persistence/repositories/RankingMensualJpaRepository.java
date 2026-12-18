package com.donatrack.incentivos.infrastructure.adapters.out.persistence.repositories;

import com.donatrack.incentivos.infrastructure.adapters.out.persistence.entities.RankingMensualEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RankingMensualJpaRepository extends JpaRepository<RankingMensualEntity, UUID> {
  @Override
  @EntityGraph(attributePaths = {"posiciones", "posiciones.perfil"})
  List<RankingMensualEntity> findAll();

  @EntityGraph(attributePaths = {"posiciones", "posiciones.perfil"})
  Optional<RankingMensualEntity> findFirstByMesAndAnio(String mes, Integer anio);

  @EntityGraph(attributePaths = {"posiciones", "posiciones.perfil"})
  Optional<RankingMensualEntity> findFirstByMesInAndAnio(Collection<String> meses, Integer anio);
}
