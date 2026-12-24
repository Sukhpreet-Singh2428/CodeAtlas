import express from "express";
import { userRouter } from "./routes/userRoutes";
import { orderRouter } from "./routes/orderRoutes";

export function createApp() {
  const app = express();
  app.use("/users", userRouter);
  app.use("/orders", orderRouter);
  return app;
}
