export function assertId(id: string): void {
  if (!id) throw new Error("Missing id");
}

export function validateEmail(email: string): boolean {
  return email.includes("@");
}

export function validateCurrency(amount: number): void {
  if (amount < 0) throw new Error("Invalid amount");
}

export function validatePayload(value: string): void {
  if (!value) throw new Error("Empty payload");
}
