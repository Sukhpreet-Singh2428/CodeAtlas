import { getUserById } from "../services/userService";
import { validatePayload } from "../utils/validator";

export function handleGetUser(id: string) {
  validatePayload(id);
  return getUserById(id);
}
