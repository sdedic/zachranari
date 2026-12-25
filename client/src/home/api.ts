import { apiFetch } from '../api/http';

// BEGIN server-side structures: public game previews.
export type GamePreview = {
  id: string;
  title: string;
  description: string;
};
// END server-side structures.

export async function getGamePreviews(signal?: AbortSignal): Promise<GamePreview[]> {
  const response = await apiFetch('/public/games/preview', { signal });
  if (!response.ok) throw new Error('Game previews unavailable');
  return response.json();
}
