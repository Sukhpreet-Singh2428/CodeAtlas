import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import App from "./App";

describe("App scaffold", () => {
  it("renders CodeAtlas foundation placeholder", () => {
    render(<App />);
    expect(screen.getByText(/CodeAtlas Foundation/i)).toBeInTheDocument();
  });
});
