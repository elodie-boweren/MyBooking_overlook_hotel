import type { NextRequest, NextResponse } from "next/server";
import { handleBffProxyRequest } from "@/lib/bff/proxy-handler";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(request: NextRequest): Promise<NextResponse> {
  return handleBffProxyRequest(request, { requireAuth: true });
}
