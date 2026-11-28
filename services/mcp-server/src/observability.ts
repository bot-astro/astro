import { readFileSync } from 'node:fs';
import { metrics } from '@opentelemetry/api';
import { OTLPMetricExporter } from '@opentelemetry/exporter-metrics-otlp-http';
import { resourceFromAttributes } from '@opentelemetry/resources';
import { MeterProvider, PeriodicExportingMetricReader } from '@opentelemetry/sdk-metrics';
import * as Sentry from '@sentry/node';
import { tryGetContext } from 'hono/context-storage';
import type { RequestIdVariables } from 'hono/request-id';
import { pino } from 'pino';

export const version = (JSON.parse(readFileSync(new URL('../package.json', import.meta.url), 'utf8')) as { version: string }).version;

export const currentRequestId = () => tryGetContext<{ Variables: RequestIdVariables }>()?.var.requestId;

export const logger = pino({
  base: undefined,
  messageKey: 'message',
  timestamp: pino.stdTimeFunctions.isoTime,
  formatters: { level: (label) => ({ level: label }) },
  mixin: () => {
    const requestId = currentRequestId();
    return requestId ? { requestId } : {};
  },
});

export function reportError(error: unknown): void {
  logger.error({ stack: error instanceof Error ? error.stack : undefined }, error instanceof Error ? error.message : String(error));
  Sentry.captureException(error);
}

if (process.env.SENTRY_DSN) {
  Sentry.init({ dsn: process.env.SENTRY_DSN, release: version, environment: process.env.SENTRY_ENVIRONMENT ?? 'production' });
}

// same convention as api-central: OTEL_ENDPOINT is the OTLP receiver, the path is added here
const meterProvider = process.env.OTEL_ENDPOINT
  ? new MeterProvider({
      resource: resourceFromAttributes({ 'service.name': 'mcp-server', 'service.version': version }),
      readers: [
        new PeriodicExportingMetricReader({
          exporter: new OTLPMetricExporter({ url: `${process.env.OTEL_ENDPOINT.replace(/\/+$/, '')}/v1/metrics` }),
          exportIntervalMillis: 30_000,
        }),
      ],
    })
  : undefined;
if (meterProvider) {
  metrics.setGlobalMeterProvider(meterProvider);
}

const meter = metrics.getMeter('mcp-server', version);
export const toolCalls = meter.createCounter('mcp.tool.calls', { description: 'Tool calls by tool and status' });
export const toolDuration = meter.createHistogram('mcp.tool.duration', {
  description: 'Duration of the api-central call of a tool',
  unit: 's',
  advice: { explicitBucketBoundaries: [0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10] },
});
export const introspectionFailures = meter.createCounter('mcp.introspection.failures', { description: 'Token introspections that failed' });

export async function flushTelemetry(): Promise<void> {
  await Promise.allSettled([meterProvider?.shutdown(), Sentry.close(2000)]);
}
