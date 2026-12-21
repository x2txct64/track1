function formatGain(gain) {
  if (gain > 0) return "+" + gain;
  if (gain < 0) return "−" + Math.abs(gain);
  return "–";
}

function formatDate(iso) {
  return new Date(iso + "T12:00:00").toLocaleDateString("en-US", {
    year: "numeric", month: "long", day: "numeric",
  });
}

function showState(state) {
  $("loading-state").hidden = state !== "loading";
  $("error-state").hidden = state !== "error";
  $("results-content").hidden = state !== "content";
  $("main").setAttribute("aria-busy", state === "loading");
}

let drivers = [];

async function loadResults() {
  showState("loading");
  try {
    const response = await fetch("/api/results/latest");
    if (!response.ok) throw new Error("Server answered " + response.status);

    const race = await response.json();
    if (!race.actualResults || race.actualResults.length === 0) {
      throw new Error("No results are available yet.");
    }

    drivers = race.actualResults;
    renderHeader(race);
    renderPodium(drivers.slice(0, 3));
    renderHighlights(drivers);
    renderTable(drivers);
    showState("content");
  } catch (err) {
    $("error-message").textContent = err.message;
    showState("error");
  }
}

function renderHeader(race) {
  $("race-name").textContent = race.raceName;
  $("race-subtitle").textContent = `Round ${race.round} of the ${race.season} season.`;
  $("round-label").textContent = `ROUND ${race.round} / ${race.season}`;
  $("round-number").textContent = race.round;
  $("race-heading-aside").hidden = false;
  document.title = `${race.raceName} | Track1`;

  $("race-circuit").textContent = race.trackName;
  $("race-location").textContent = `${race.locality}, ${race.country}`;
  $("race-date").textContent = formatDate(race.date);
}

function renderPodium(top3) {
  $("podium-grid").innerHTML = top3.map((d) => `
    <article class="relative rounded-[5px] border border-line bg-[#ffffff02] p-6">
      ${teamNotch(d.team, "inset-y-0 rounded-l-[4px]")}
      <p class="text-[8px] tracking-[1.5px] text-muted">P${d.position}</p>
      <h3 class="mt-3 text-[22px] font-semibold tracking-[-.5px]">${esc(d.name)}</h3>
      <p class="mt-1 text-[12px] text-muted">${esc(d.team)}</p>
      <p class="mt-6 font-mono text-[12px] text-[#c4c4ca]">${esc(d.raceTime || d.status)}</p>
    </article>
  `).join("");
}

function renderHighlights(list) {
  const laps = Math.max(...list.map((d) => d.laps));
  $("race-laps").textContent = `${laps} laps`;
  $("race-entrants").textContent = `${list.length} drivers started`;

  const fastest = list.find((d) => d.fastestRank === 1);
  $("fastest-time").textContent = fastest ? fastest.fastestLap : "–";
  $("fastest-driver").textContent = fastest ? fastest.name : "Not recorded";

  const movers = list.filter((d) => d.qualifyingPosition > 0);
  const best = movers.reduce(
    (a, b) => (b.qualifyingPosition - b.position > a.qualifyingPosition - a.position ? b : a),
    movers[0]
  );
  const gain = best.qualifyingPosition - best.position;
  $("mover-gain").textContent = formatGain(gain) + " places";
  $("mover-driver").textContent = best.name;
}

function renderTable(list) {
  $("classification-body").innerHTML = list.map((d) => {
    const gain = d.qualifyingPosition > 0 ? d.qualifyingPosition - d.position : 0;
    return `
      <tr class="border-b border-line">
        <td class="relative px-[18px] py-[15px] font-semibold">${teamNotch(d.team, "inset-y-0")}${d.position}</td>
        <td class="px-[18px] py-[15px]">${esc(d.name)}</td>
        <td class="px-[18px] py-[15px] text-muted">${esc(d.team)}</td>
        <td class="px-[18px] py-[15px]">${d.qualifyingPosition || "PL"}</td>
        <td class="px-[18px] py-[15px]">${formatGain(gain)}</td>
        <td class="px-[18px] py-[15px]">${d.laps}</td>
        <td class="px-[18px] py-[15px]">${esc(d.raceTime || d.status)}</td>
        <td class="px-[18px] py-[15px] text-right">${d.currentPoints}</td>
      </tr>`;
  }).join("");
}

$("driver-search").addEventListener("input", (event) => {
  const query = event.target.value.trim().toLowerCase();
  const matches = drivers.filter((d) =>
    d.name.toLowerCase().includes(query) || d.team.toLowerCase().includes(query)
  );
  renderTable(matches);
});

$("retry-button").addEventListener("click", loadResults);
loadResults();
