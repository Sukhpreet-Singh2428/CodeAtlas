import { createOrder } from "../services/orderService";

export function handleCreateOrder(userId: string, amount: number) {
  return createOrder(userId, amount);
}
