/** Something the person can understand and fix. The message is shown to them as is. */
export class AppError extends Error {
  constructor(message: string, readonly code: "invalid" | "not_found" | "pin" | "blocked" | "throttled" = "invalid") {
    super(message);
    this.name = "AppError";
  }
}
