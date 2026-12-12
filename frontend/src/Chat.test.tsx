import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { vi, it, expect } from "vitest";
import Chat from "./Chat";

it("shows the bot answer and sources", async () => {
  globalThis.fetch = vi.fn().mockResolvedValue({
    ok: true,
    json: async () => ({ answer: "Use SPF daily", sources: ["ingredients/spf.pdf"], agents: ["INGREDIENT"] }),
  }) as unknown as typeof fetch;

  render(<Chat />);
  await userEvent.type(screen.getByPlaceholderText(/skincare/i), "sunscreen?{enter}");

  expect(await screen.findByText("Use SPF daily")).toBeInTheDocument();
  expect(screen.getByText(/Sources \(1\)/)).toBeInTheDocument();
});

it("shows an error when the API fails", async () => {
  globalThis.fetch = vi.fn().mockResolvedValue({
    ok: false,
    json: async () => ({ error: "LLM call failed" }),
  }) as unknown as typeof fetch;

  render(<Chat />);
  await userEvent.type(screen.getByPlaceholderText(/skincare/i), "hi{enter}");
  expect(await screen.findByText(/LLM call failed/)).toBeInTheDocument();
});
