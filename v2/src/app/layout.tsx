import type { Metadata, Viewport } from "next";
import { cookies } from "next/headers";
import "@fontsource-variable/fraunces/wght.css";
import "@fontsource-variable/inter/wght.css";
import "@fontsource-variable/jetbrains-mono/wght.css";
import "./globals.css";
import { Toaster } from "@/components/toaster";

export const metadata: Metadata = {
  title: { default: "PocketWallet: family pocket money, with quiet control", template: "%s | PocketWallet" },
  description: "A wallet for students, funded by their parents. Set monthly limits, answer money requests and see where it goes.",
};
// "resizes-content" keeps a sheet's buttons above the phone's keyboard.
export const viewport: Viewport = { themeColor: "#090a0d", interactiveWidget: "resizes-content" };

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  const theme = (await cookies()).get("theme")?.value ?? "dark";
  return (
    <html lang="en-IN" data-theme={theme}>
      <body>
        <a className="skip" href="#main">Skip to content</a>
        <Toaster>{children}</Toaster>
      </body>
    </html>
  );
}
