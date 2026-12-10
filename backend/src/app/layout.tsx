import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "APK Modifier Backend API",
  description: "Recipe catalog, compatibility metadata, and versioning API for APK Modifier"
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body style={{ margin: 0, backgroundColor: "#0B0F14" }}>{children}</body>
    </html>
  );
}
