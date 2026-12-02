#!/usr/bin/env bash
# Writes the README coverage badge from the aggregated JaCoCo CSV.
#
# The badge shows LINE coverage, because the CI coverage gate is set in lines. It sums the
# LINE_MISSED and LINE_COVERED columns of every class, and it needs no outside service.
#
# Usage: scripts/coverage-badge.sh <jacocoAggregatedReport.csv> <output.svg>
set -euo pipefail

csv="$1"
svg="$2"

percent=$(awk -F, '
  NR == 1 {
    for (i = 1; i <= NF; i++) { if ($i == "LINE_MISSED") m = i; if ($i == "LINE_COVERED") c = i }
    if (!m || !c) { print "The CSV has no LINE_MISSED or LINE_COVERED column." > "/dev/stderr"; failed = 1; exit 1 }
    next
  }
  { missed += $m; covered += $c }
  END {
    if (failed) exit 1
    if (missed + covered == 0) { print "The CSV counts no line." > "/dev/stderr"; exit 1 }
    printf "%.1f", 100 * covered / (missed + covered)
  }' "$csv")

# The colour steps follow the common coverage badge scale.
color=$(awk -v p="$percent" 'BEGIN {
  if (p >= 90) print "#4c1"; else if (p >= 80) print "#97ca00"; else if (p >= 70) print "#a4a61d";
  else if (p >= 60) print "#dfb317"; else if (p >= 50) print "#fe7d37"; else print "#e05d44" }')

value="${percent}%"

cat > "$svg" <<SVG
<svg xmlns="http://www.w3.org/2000/svg" width="112" height="20" role="img" aria-label="coverage: ${value}">
<title>coverage: ${value}</title>
<linearGradient id="s" x2="0" y2="100%"><stop offset="0" stop-color="#bbb" stop-opacity=".1"/><stop offset="1" stop-opacity=".1"/></linearGradient>
<clipPath id="r"><rect width="112" height="20" rx="3" fill="#fff"/></clipPath>
<g clip-path="url(#r)"><rect width="61" height="20" fill="#555"/><rect x="61" width="51" height="20" fill="${color}"/><rect width="112" height="20" fill="url(#s)"/></g>
<g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" font-size="11"><text x="30.5" y="14">coverage</text><text x="86.5" y="14">${value}</text></g>
</svg>
SVG

echo "Line coverage: ${value}"
