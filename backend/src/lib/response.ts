import { NextResponse } from "next/server";

export const API_VERSION = "2.0.0";

export function getCatalogVersion(): string {
  return process.env.CATALOG_VERSION || "2026.12.5";
}

export function jsonSuccess<T>(
  data: T,
  options?: {
    status?: number;
    cacheControl?: string;
  }
) {
  return NextResponse.json(
    {
      success: true,
      data,
      meta: {
        apiVersion: API_VERSION,
        catalogVersion: getCatalogVersion(),
        generatedAt: new Date().toISOString()
      },
      error: null
    },
    {
      status: options?.status ?? 200,
      headers: {
        "Cache-Control":
          options?.cacheControl ?? "public, s-maxage=60, stale-while-revalidate=300"
      }
    }
  );
}

export function jsonError(
  code: string,
  message: string,
  status = 400
) {
  return NextResponse.json(
    {
      success: false,
      data: null,
      meta: {
        apiVersion: API_VERSION,
        catalogVersion: getCatalogVersion(),
        generatedAt: new Date().toISOString()
      },
      error: {
        code,
        message
      }
    },
    {
      status,
      headers: {
        "Cache-Control": "no-store"
      }
    }
  );
}
