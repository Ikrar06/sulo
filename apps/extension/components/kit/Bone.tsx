// One gray shape of a page that is still loading: as wide, tall and round as what comes in its place.

export function Bone({ w, h, radius, mt, sky = false }: { w: number | string; h: number; radius?: number; mt?: number; /** On the sky instead of the sheet. */ sky?: boolean }) {
  return <span aria-hidden="true" data-sky={sky || undefined} className="bone" style={{ width: w, height: h, borderRadius: radius, marginTop: mt }} />;
}
