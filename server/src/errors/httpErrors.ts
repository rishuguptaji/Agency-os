export class AppHttpError extends Error {
  public readonly statusCode: number;
  public readonly code: string;

  constructor(statusCode: number, code: string, message: string) {
    super(message);
    this.name = "AppHttpError";
    this.statusCode = statusCode;
    this.code = code;
  }
}

export class UnauthorizedError extends AppHttpError {
  constructor(code = "UNAUTHENTICATED", message = "Authentication required.") {
    super(401, code, message);
  }
}

export class ForbiddenError extends AppHttpError {
  constructor(code = "FORBIDDEN", message = "You do not have permission to perform this action.") {
    super(403, code, message);
  }
}

export class NotFoundError extends AppHttpError {
  constructor(code = "NOT_FOUND", message = "Resource not found.") {
    super(404, code, message);
  }
}

export class BadRequestError extends AppHttpError {
  constructor(code = "BAD_REQUEST", message = "Invalid request.") {
    super(400, code, message);
  }
}

export class ServiceNotConfiguredError extends AppHttpError {
  constructor(service: string) {
    super(503, "SERVICE_NOT_CONFIGURED", `${service} is not configured on this server.`);
  }
}
