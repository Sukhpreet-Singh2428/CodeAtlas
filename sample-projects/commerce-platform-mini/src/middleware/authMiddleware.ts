import { validateSession } from "./sessionService";
import { assertId } from "../utils/validator";

export function requireAuth(token: string) {
  assertId(token);
  return validateSession(token);
}

export function isAuthorized(role: string) {
  return role === "admin";
}
