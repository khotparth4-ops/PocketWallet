import type { Metadata, Viewport } from "next";
import { cookies } from "next/headers";
import "@fontsource-variable/anek-latin/wdth.css";
import "./globals.css";
import { Toaster } from "@/components/toaster";

export const metadata: Metadata = {
  title: { default: "PocketWallet: pocket money that lasts the month", template: "%s | PocketWallet" },
  description: "A wallet for students, funded by their parents. Set monthly limits, answer money requests and see where it goes.",
};
export const viewport: Viewport = {
  themeColor: [{ media: "(prefers-color-scheme: light)", color: "#f1f0f8" }, { media: "(prefers-color-scheme: dark)", color: "#151229" }],
};

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  const theme = (await cookies()).get("theme")?.value;
  return (
    <html lang="en-IN" data-theme={theme === "light" || theme === "dark" ? theme : undefined}>
      <body>
        <a className="skip" href="#main">Skip to content</a>
        <Toaster>{children}</Toaster>
      </body>
    </html>
  );
}
