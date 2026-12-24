export interface User {
  id: string;
  email: string;
  orderCount: number;
}

export function formatUser(user: User): User {
  return { ...user, email: user.email.toLowerCase() };
}
