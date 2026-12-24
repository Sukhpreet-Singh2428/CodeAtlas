import { handleGetUser } from "../controllers/userController";

export const userRouter = {
  get: handleGetUser,
};
