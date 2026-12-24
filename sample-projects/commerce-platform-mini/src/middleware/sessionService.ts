import { isAuthorized } from "./authMiddleware";

export function validateSession(token: string) {
  return token.length > 0 && isAuthorized("admin");
}
