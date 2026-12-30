const NS = "http://www.w3.org/2000/svg";
const FALLBACK_COLOR = "#898990";

const W = 960;
const H = 520;
const M = { top: 20, right: 24, bottom: 36, left: 52 };
const PLOT_W = W - M.left - M.right;
const PLOT_H = H - M.top - M.bottom;

let rounds = [];
let everyone = [];
let activeIndex = null;

function svgEl(tag, attrs = {}, text) {
  const node = document.createElementNS(NS, tag);
  for (const key in attrs) node.setAttribute(key, attrs[key]);
  if (text !== undefined) node.textContent = text;
  return node;
}

function htmlEl(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

function lineKey(driver) {
  const key = htmlEl("span", "inline-block h-0.5 w-3.5 shrink-0 rounded-full");
  key.style.background = driver.color;
  return key;
}

function showState(state) {
  $("loading-state").hidden = state !== "loading";
  $("error-state").hidden = state !== "error";
  $("compare-content").hidden = state !== "content";
  $("main").setAttribute("aria-busy", state === "loading");
}

function fmt(value) {
  return Number.isInteger(value) ? String(value) : value.toFixed(1);
}

function niceStep(max) {
  const raw = Math.max(max, 1) / 5;
  const power = Math.pow(10, Math.floor(Math.log10(raw)));
  const f = raw / power;
  const multiple = f <= 1 ? 1 : f <= 2 ? 2 : f <= 2.5 ? 2.5 : f <= 5 ? 5 : 10;
  return multiple * power;
}

async function load() {
  showState("loading");
  try {
    const [standingsResponse, progressResponse] = await Promise.all([
      fetch("/api/standings/current"),
      fetch("/api/drivers/current/progress"),
    ]);
    if (!standingsResponse.ok) throw new Error("Server answered " + standingsResponse.status);
    if (!progressResponse.ok) throw new Error("Server answered " + progressResponse.status);

    const standings = await standingsResponse.json();
    const progress = await progressResponse.json();

    rounds = progress.rounds;
    const roster = standings.sortedStandings || [];
    if (roster.length === 0 || rounds.length === 0) {
      throw new Error("No season data is available yet.");
    }

    everyone = roster
      .filter((d) => progress.points[d.driverId])
      .map((d) => ({
        driverId: d.driverId,
        name: d.name,
        code: d.code,
        team: d.team,
        points: progress.points[d.driverId],
        color: TEAM_COLORS[d.team] || FALLBACK_COLOR,
      }));

    $("compare-subtitle").textContent =
      `Hover the chart to see scores.`;

    showState("content");
    drawChart();
  } catch (err) {
    $("error-message").textContent = err.message;
    showState("error");
  }
}

function drawChart() {
  const chart = $("chart");
  chart.replaceChildren();
  hideTooltip();

  const count = rounds.length;
  const maxPoints = Math.max(...everyone.flatMap((d) => d.points));
  const step = niceStep(maxPoints);
  const yMax = Math.ceil(Math.max(maxPoints, 1) / step) * step;

  const x = (i) => M.left + (count === 1 ? PLOT_W / 2 : (i / (count - 1)) * PLOT_W);
  const y = (value) => M.top + PLOT_H - (value / yMax) * PLOT_H;

  const svg = svgEl("svg", { viewBox: `0 0 ${W} ${H}`, width: "100%", role: "img" });
  svg.style.display = "block";
  svg.style.overflow = "visible";

  const leader = everyone.reduce((a, b) => (b.points[count - 1] > a.points[count - 1] ? b : a));
  chart.setAttribute("aria-label",
    `Line chart of championship points for all ${everyone.length} drivers over ${count} rounds. ` +
    `${leader.name} leads on ${fmt(leader.points[count - 1])} points. Hover or use the arrow keys to read each round.`);

  for (let value = 0; value <= yMax + 1e-9; value += step) {
    const yy = y(value);
    svg.append(svgEl("line", {
      x1: M.left, x2: M.left + PLOT_W, y1: yy, y2: yy,
      style: "stroke: var(--grid); stroke-width: 1",
    }));
    svg.append(svgEl("text", {
      x: M.left - 10, y: yy + 4, "text-anchor": "end",
      style: "fill: var(--text-secondary); font-size: 11px",
    }, fmt(value)));
  }

  const everyOther = count > 14;
  rounds.forEach((r, i) => {
    if (everyOther && i % 2 === 1 && i !== count - 1) return;
    svg.append(svgEl("text", {
      x: x(i), y: M.top + PLOT_H + 20, "text-anchor": "middle",
      style: "fill: var(--text-secondary); font-size: 11px",
    }, String(r.round)));
  });

  const byPoints = [...everyone].sort((a, b) => a.points[count - 1] - b.points[count - 1]);
  for (const d of byPoints) {
    const path = d.points.map((v, i) => `${i === 0 ? "M" : "L"}${x(i).toFixed(1)} ${y(v).toFixed(1)}`).join(" ");
    svg.append(svgEl("path", {
      d: path, fill: "none", stroke: d.color,
      "stroke-width": 1.75, "stroke-linecap": "round", "stroke-linejoin": "round",
    }));
  }

  const cross = svgEl("line", {
    y1: M.top, y2: M.top + PLOT_H, visibility: "hidden",
    style: "stroke: var(--text-secondary); stroke-width: 1",
  });
  svg.append(cross);

  const dots = everyone.map((d) => {
    const dot = svgEl("circle", {
      r: 3.5, visibility: "hidden", fill: d.color,
      style: "stroke: var(--surface-1); stroke-width: 2",
    });
    svg.append(dot);
    return dot;
  });

  const hit = svgEl("rect", {
    x: M.left, y: M.top, width: PLOT_W, height: PLOT_H, fill: "transparent",
  });
  svg.append(hit);
  chart.append(svg);

  function show(index) {
    activeIndex = Math.max(0, Math.min(count - 1, index));
    const xx = x(activeIndex);
    cross.setAttribute("x1", xx);
    cross.setAttribute("x2", xx);
    cross.setAttribute("visibility", "visible");
    everyone.forEach((d, i) => {
      dots[i].setAttribute("cx", xx);
      dots[i].setAttribute("cy", y(d.points[activeIndex]));
      dots[i].setAttribute("visibility", "visible");
    });
    showTooltip(activeIndex, xx);
  }

  function hide() {
    activeIndex = null;
    cross.setAttribute("visibility", "hidden");
    dots.forEach((d) => d.setAttribute("visibility", "hidden"));
    hideTooltip();
  }

  hit.addEventListener("pointermove", (event) => {
    const box = svg.getBoundingClientRect();
    const svgX = ((event.clientX - box.left) / box.width) * W;
    const index = count === 1 ? 0 : Math.round(((svgX - M.left) / PLOT_W) * (count - 1));
    show(index);
  });
  hit.addEventListener("pointerleave", hide);

  chart.onkeydown = (event) => {
    if (event.key === "ArrowRight") { show(activeIndex === null ? 0 : activeIndex + 1); event.preventDefault(); }
    else if (event.key === "ArrowLeft") { show(activeIndex === null ? count - 1 : activeIndex - 1); event.preventDefault(); }
    else if (event.key === "Escape") { hide(); }
  };
  chart.onblur = hide;
}

function showTooltip(index, svgX) {
  const tip = $("chart-tooltip");
  const frame = $("chart-frame");
  tip.replaceChildren();

  const round = rounds[index];
  tip.append(htmlEl("p", "mb-2 text-[11px] text-muted", `Round ${round.round} · ${round.raceName}`));

  const rows = [...everyone]
    .map((d) => ({ d, value: d.points[index] }))
    .sort((a, b) => b.value - a.value || a.d.name.localeCompare(b.d.name));

  const grid = htmlEl("div", "grid grid-flow-col gap-x-7");
  grid.style.gridTemplateRows = `repeat(${Math.ceil(rows.length / 2)}, auto)`;

  for (const row of rows) {
    const line = htmlEl("div", "flex items-center justify-between gap-4 py-[2px]");
    const left = htmlEl("span", "flex items-center gap-2 text-[11px] text-ink");
    left.append(lineKey(row.d), document.createTextNode(row.d.name));
    line.append(left, htmlEl("span", "text-[12px] font-semibold tabular-nums", fmt(row.value)));
    grid.append(line);
  }
  tip.append(grid);

  tip.classList.remove("hidden");
  const frameWidth = frame.getBoundingClientRect().width;
  const px = (svgX / W) * frameWidth;
  const tipWidth = tip.offsetWidth;
  const left = px + 16 + tipWidth > frameWidth ? px - 16 - tipWidth : px + 16;
  tip.style.left = Math.max(0, left) + "px";
  tip.style.top = "8px";
}

function hideTooltip() {
  $("chart-tooltip").classList.add("hidden");
}

$("retry-button").addEventListener("click", load);
load();
