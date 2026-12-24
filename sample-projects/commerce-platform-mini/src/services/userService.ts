import { listOrdersForUser } from "./orderService";
import { validateEmail, assertId } from "@utils/validator";
import { formatUser } from "../models";
import type { User } from "../models/User";

export function getUserById(id: string): User {
  assertId(id);
  const orders = listOrdersForUser(id);
  return formatUser({ id, email: "demo@codeatlas.dev", orderCount: orders.length });
}

export function registerEmail(email: string): boolean {
  return validateEmail(email);
}
