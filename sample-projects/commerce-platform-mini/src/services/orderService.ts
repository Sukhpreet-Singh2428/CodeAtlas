import { getUserById } from "./userService";
import { validateCurrency } from "../utils/validator";
import { legacyHook } from "../missing/deletedModule";

export function listOrdersForUser(userId: string) {
  return [{ id: "ord-1", userId }];
}

export function createOrder(userId: string, amount: number) {
  validateCurrency(amount);
  const user = getUserById(userId);
  return legacyHook(user.id, amount);
}
