const concepts = [
  { name: 'Limits', x: 70, y: 50 },
  { name: 'Functions', x: 250, y: 30 },
  { name: 'Vectors', x: 380, y: 95 },
  { name: 'Derivatives', x: 160, y: 140 },
  { name: 'Gradients', x: 310, y: 205 },
  { name: 'Chain rule', x: 80, y: 235 },
  { name: 'Backpropagation', x: 205, y: 310 },
]

const links = [
  [0, 3],
  [1, 3],
  [2, 4],
  [3, 4],
  [3, 5],
  [4, 6],
  [5, 6],
]

/** What the app does, in a picture: ideas linked to the ones they build on, with one marked for study. */
export default function ConceptMap() {
  return (
    <svg viewBox="0 0 440 345" aria-hidden="true" className="hidden w-full max-w-lg md:block">
      {links.map(([from, to]) => (
        <line
          key={`${from}-${to}`}
          x1={concepts[from].x}
          y1={concepts[from].y}
          x2={concepts[to].x}
          y2={concepts[to].y}
          className="stroke-white/40"
          strokeWidth="1.5"
        />
      ))}
      {concepts.map(({ name, x, y }, index) => {
        const isMarked = index === concepts.length - 1
        const width = name.length * 8.5 + 20
        return (
          <g key={name}>
            <rect
              x={x - width / 2}
              y={y - 16}
              width={width}
              height="32"
              rx="3"
              className={isMarked ? 'fill-marker' : 'fill-ink'}
            />
            <text
              x={x}
              y={y + 5}
              textAnchor="middle"
              className={isMarked ? 'fill-ink font-semibold' : 'fill-white'}
              fontSize="16"
            >
              {name}
            </text>
          </g>
        )
      })}
    </svg>
  )
}
