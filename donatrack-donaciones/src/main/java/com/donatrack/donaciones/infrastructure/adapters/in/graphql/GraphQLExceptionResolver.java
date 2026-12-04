package com.donatrack.donaciones.infrastructure.adapters.in.graphql;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Traduce excepciones de seguridad y validación de negocio en resolvers GraphQL hacia códigos de
 * error semánticos (FORBIDDEN / BAD_REQUEST) en lugar de INTERNAL_ERROR genéricos.
 */
@Component
public class GraphQLExceptionResolver extends DataFetcherExceptionResolverAdapter {

  @Override
  protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
    if (ex instanceof AccessDeniedException) {
      return GraphqlErrorBuilder.newError(env)
          .errorType(ErrorType.FORBIDDEN)
          .message(ex.getMessage())
          .build();
    }
    if (ex instanceof IllegalArgumentException) {
      return GraphqlErrorBuilder.newError(env)
          .errorType(ErrorType.BAD_REQUEST)
          .message(ex.getMessage())
          .build();
    }
    return null;
  }
}
