import { Router } from '@angular/router';

/** The address of a place in Settings → Places, which opens it and brings it into view. */
export function placeLink(placeId: string): string {
  return `/settings/places?place=${encodeURIComponent(placeId)}`;
}

/** Opens a place in Settings → Places. */
export function openPlace(router: Router, placeId: string): void {
  void router.navigate(['/settings/places'], { queryParams: { place: placeId } });
}
