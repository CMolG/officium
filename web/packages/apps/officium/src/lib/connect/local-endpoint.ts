/** Officium Local's MCP endpoint: the API's published address, which is the one the README gives. */
export function localMcpEndpoint(publicApiUrl: string | undefined): string {
  const base = (publicApiUrl?.trim() || "http://127.0.0.1:8190").replace(/\/+$/, "");
  return `${base}/officium/mcp`;
}
