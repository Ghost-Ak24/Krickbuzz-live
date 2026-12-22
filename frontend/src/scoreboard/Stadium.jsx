import { memo } from "react";
// A fixed seed keeps the floodlit crowd still across score updates.
export default memo(function Stadium() {
  let seed = 71;
  const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  return (
    <svg
      aria-hidden="true"
      className="stadium"
      viewBox="0 0 860 340"
      preserveAspectRatio="xMidYMid slice"
    >
      <defs>
        <linearGradient id="sky" x2="0" y2="1">
          <stop stopColor="#101934" />
          <stop offset=".4" stopColor="#355ca6" />
          <stop offset=".65" stopColor="#bc93ad" />
          <stop offset="1" stopColor="#465380" />
        </linearGradient>
        <linearGradient id="grass" x2=".1" y2="1">
          <stop stopColor="#7fb372" />
          <stop offset=".5" stopColor="#357655" />
          <stop offset="1" stopColor="#142f36" />
        </linearGradient>
        <radialGradient id="glow">
          <stop stopColor="#fff" />
          <stop offset=".23" stopColor="#a5dcff" stopOpacity=".73" />
          <stop offset="1" stopColor="#779dff" stopOpacity="0" />
        </radialGradient>
        <pattern id="lights" width="7" height="6" patternUnits="userSpaceOnUse">
          <circle cx="3" cy="3" r="2.65" fill="white" />
        </pattern>
        <pattern
          id="stands"
          width="120"
          height="50"
          patternUnits="userSpaceOnUse"
        >
          <rect width="120" height="50" fill="#101e40" />
          {Array.from({ length: 650 }, (_, i) => (
            <rect
              key={i}
              x={random() * 120}
              y={random() * 50}
              width={random() * 2 + 0.6}
              height="1.5"
              fill={
                ["#a1c7fe", "#788bbf", "#fefeff", "#e39661", "#4480f2"][i % 5]
              }
              opacity={random()}
            />
          ))}
        </pattern>
      </defs>
      <rect width="860" height="340" fill="url(#sky)" />
      {Array.from({ length: 80 }, (_, i) => (
        <circle
          key={i}
          cx={random() * 860}
          cy={random() * 170}
          r={random()}
          fill="white"
          opacity=".4"
        />
      ))}
      {Array.from({ length: 48 }, (_, i) => (
        <rect
          key={i}
          x={i * 18}
          y={120 + random() * 46}
          width={10 + random() * 18}
          height="80"
          fill="#273d6c"
          opacity=".64"
        />
      ))}
      {[
        [315, 55, 1],
        [477, 111, 0.5],
        [676, 95, 0.65],
        [798, 42, 1.12],
      ].map(([x, y, k]) => (
        <g
          key={x}
          transform={"translate(" + x + " " + y + ") scale(" + k + ")"}
        >
          <path d="M-3 0L-7 150H7L3 0Z" fill="#1a2946" />
          <path d="M0 0L3 140" stroke="#6884bd" strokeWidth="2" />
          <ellipse rx="130" ry="105" fill="url(#glow)" />
          <g transform={"rotate(" + (x > 520 ? 12 : -12) + ")"}>
            <rect x="-35" y="-18" width="70" height="36" fill="#bbe0ff" />
            <rect x="-35" y="-18" width="70" height="36" fill="url(#lights)" />
          </g>
          <path
            d={
              x > 520
                ? "M-35 4L-300 265H-55L34 15Z"
                : "M-35 16L80 265H355L35 6Z"
            }
            fill="#d3f8ff"
            opacity=".08"
          />
        </g>
      ))}
      <path
        d="M0 40 Q490 240 860 113V310H0Z"
        fill="url(#stands)"
        stroke="#0c162e"
        strokeWidth="8"
      />
      {[0, 32, 58].map((n) => (
        <g key={n} transform={"translate(0 " + n + ")"}>
          <path
            d="M0 40 Q490 240 860 113"
            fill="none"
            stroke="#102449"
            strokeWidth="11"
          />
          <path
            d="M0 40 Q490 240 860 113"
            fill="none"
            stroke="#6098ff"
            strokeWidth="4"
          />
          <path
            d="M0 40 Q490 240 860 113"
            fill="none"
            stroke="#ecffff"
            strokeDasharray="17 4"
            strokeWidth="2"
          />
        </g>
      ))}
      <ellipse
        cx="550"
        cy="323"
        rx="495"
        ry="95"
        fill="url(#grass)"
        stroke="#d2e8ed"
        strokeWidth="3"
      />
      {Array.from({ length: 8 }, (_, i) => (
        <path
          key={i}
          d={
            "M" +
            (335 + i * 59) +
            " 241 l" +
            (i - 4) * 38 +
            " 106h76l" +
            (-(i - 4) * 38 - 46) +
            " -106Z"
          }
          fill="#abd980"
          opacity=".13"
        />
      ))}
      <ellipse
        cx="550"
        cy="292"
        rx="192"
        ry="34"
        fill="none"
        stroke="white"
        strokeDasharray="4 5"
        opacity=".65"
      />
      <path d="M474 280L628 280L665 302H441Z" fill="#c4b488" />
      {[475, 628].map((x) => (
        <g key={x}>
          <path
            d="M0 0v-10h5v10m-2.5 0v-10"
            transform={"translate(" + x + " 290)"}
            fill="none"
            stroke="white"
            strokeWidth="1.4"
          />
        </g>
      ))}
    </svg>
  );
});
