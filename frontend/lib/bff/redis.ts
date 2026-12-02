import "server-only";

import Redis from "ioredis";
import { getBffConfig, type BffConfig } from "@/lib/bff/config";

export class BffRedisUnavailableError extends Error {
  constructor(message = "Session store temporarily unavailable", cause?: unknown) {
    super(message);
    this.name = "BffRedisUnavailableError";
    if (cause !== undefined) {
      this.cause = cause;
    }
  }
}

export interface BffRedisLike {
  get(key: string): Promise<string | null>;
  set(key: string, value: string, secondsToken: "EX", seconds: number): Promise<string | null>;
  del(...keys: string[]): Promise<number>;
  expire(key: string, seconds: number): Promise<number>;
  sadd(key: string, ...members: string[]): Promise<number>;
  srem(key: string, ...members: string[]): Promise<number>;
  call(command: string, ...args: (string | number)[]): Promise<unknown>;
  eval(script: string, numkeys: number, ...args: (string | number)[]): Promise<unknown>;
  scan(
    cursor: string,
    matchToken: "MATCH",
    pattern: string,
    countToken: "COUNT",
    count: number,
  ): Promise<[string, string[]]>;
  quit?(): Promise<string>;
}

let cachedClient: BffRedisLike | null = null;

export function getRedisClient(config?: BffConfig): BffRedisLike {
  if (cachedClient) {
    return cachedClient;
  }

  const cfg = config ?? getBffConfig();
  const client = new Redis(cfg.redisUrl, {
    commandTimeout: cfg.redisCommandTimeoutMs,
    connectTimeout: cfg.redisCommandTimeoutMs,
    maxRetriesPerRequest: 1,
    enableOfflineQueue: false,
    retryStrategy(times) {
      if (times > 3) {
        return null;
      }
      return Math.min(times * 100, 500);
    },
  });

  // Prevent unhandled error events from crashing the Next.js server process
  client.on("error", () => {
    // Errors are surfaced on command execution and converted to BffRedisUnavailableError
  });

  const adapted: BffRedisLike = client as unknown as BffRedisLike;
  cachedClient = adapted;
  return adapted;
}

export function setRedisClientForTest(client: BffRedisLike | null): void {
  cachedClient = client;
}

export async function closeRedisClient(): Promise<void> {
  if (cachedClient && typeof cachedClient.quit === "function") {
    try {
      await cachedClient.quit();
    } catch {
      // ignore close errors during shutdown
    }
  }
  cachedClient = null;
}
