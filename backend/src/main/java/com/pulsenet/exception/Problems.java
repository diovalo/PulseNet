package com.pulsenet.exception;

import com.pulsenet.common.web.CorrelationIdFilter;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Factory for the one error format the API uses (RFC 9457 plus code and correlationId). */
public final class Problems {

  private Problems() {}

  public static ProblemDetail of(HttpStatusCode status, String code, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    return decorate(problem, code);
  }

  static ProblemDetail decorate(ProblemDetail problem, String code) {
    problem.setProperty("code", code);
    problem.setProperty("correlationId", MDC.get(CorrelationIdFilter.MDC_KEY));
    return problem;
  }
}
