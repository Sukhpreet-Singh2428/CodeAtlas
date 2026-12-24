import { handleCreateOrder } from "../controllers/orderController";

export const orderRouter = {
  create: handleCreateOrder,
};
