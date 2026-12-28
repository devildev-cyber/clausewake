import type { Comparison } from './types';

export const MAX_BYTES = 30 * 1024 * 1024;

async function check(response: Response): Promise<Response> {
  if (response.ok) return response;
  let message = `The server answered with status ${response.status}.`;
  try {
    const body: unknown = await response.json();
    if (body && typeof body === 'object' && 'error' in body) message = String(body.error);
  } catch {
    // The status is all that is known.
  }
  throw new Error(message);
}

/** The comparison that was started from the command line or before a reload, if there is one. */
export async function latest(): Promise<Comparison | null> {
  const response = await check(await fetch('/api/comparison'));
  return response.status === 204 ? null : ((await response.json()) as Comparison);
}

async function upload(file: File): Promise<string> {
  if (file.size > MAX_BYTES) throw new Error(`${file.name} is larger than 30 MB.`);
  const response = await fetch(`/api/files?name=${encodeURIComponent(file.name)}`, {
    method: 'POST',
    headers: { 'X-Clausewake': '1', 'Content-Type': 'application/pdf' },
    body: file,
  });
  return ((await (await check(response)).json()) as { id: string }).id;
}

export async function compare(oldFile: File, newFile: File): Promise<Comparison> {
  const oldId = await upload(oldFile);
  const newId = await upload(newFile);
  const response = await fetch('/api/comparison', {
    method: 'POST',
    headers: { 'X-Clausewake': '1', 'Content-Type': 'application/json' },
    body: JSON.stringify({ old: oldId, new: newId }),
  });
  return (await (await check(response)).json()) as Comparison;
}

export function pageImage(id: string, page: number): string {
  return `/api/files/${id}/pages/${page}.png`;
}
