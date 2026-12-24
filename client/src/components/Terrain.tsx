export function Terrain() {
  return (
    <div className="terrain" aria-hidden="true">
      <div className="contour contour-one" />
      <div className="contour contour-two" />
      <div className="contour contour-three" />
      <div className="beacon"><span>+</span></div>
      <span className="terrain-label">RESCUE BASE / 01</span>
    </div>
  );
}
