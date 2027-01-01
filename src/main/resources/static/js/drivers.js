let drivers = [];

function showState(state) {
  $("loading-state").hidden = state !== "loading";
  $("error-state").hidden = state !== "error";
  $("drivers-content").hidden = state !== "content";
  $("main").setAttribute("aria-busy", state === "loading");
}

async function loadDrivers() {
  showState("loading");
  try {
    const response = await fetch("/api/standings/current");
    if (!response.ok) throw new Error("Server answered " + response.status);

    const standings = await response.json();
    drivers = standings.sortedStandings;
    if (!drivers || drivers.length === 0) throw new Error("No drivers are available yet.");

    $("drivers-subtitle").textContent =
      `${drivers.length} drivers on the ${standings.season} grid, grouped by team.`;
    renderGrid(drivers);
    showState("content");
  } catch (err) {
    $("error-message").textContent = err.message;
    showState("error");
  }
}

function groupByTeam(list) {
  const order = [];
  const byTeam = {};
  for (const d of list) {
    if (!byTeam[d.team]) {
      byTeam[d.team] = [];
      order.push(d.team);
    }
    byTeam[d.team].push(d);
  }
  return order.flatMap((team) => byTeam[team]);
}

function renderGrid(list) {
  $("drivers-grid").innerHTML = groupByTeam(list).map((d) => `
    <article class="relative overflow-hidden rounded-[5px] border border-line bg-[#ffffff02] p-6 pl-7">
      ${teamNotch(d.team, "inset-y-0")}
      <div class="flex items-start justify-between gap-3">
        <span class="font-display text-[34px] leading-none font-semibold">${d.driverNum || "–"}</span>
        <span class="font-mono text-[11px] tracking-[1px] text-muted">${esc(d.code)}</span>
      </div>
      <h2 class="mt-6 text-[19px] font-semibold tracking-[-.3px]">${esc(d.name)}</h2>
      <p class="mt-1 text-[12px] text-muted">${esc(d.team)}</p>
      <p class="mt-5 text-[10px] tracking-[1px] text-[#85858f]">${esc(d.nationality.toUpperCase())}</p>
    </article>
  `).join("");
}

$("driver-search").addEventListener("input", (event) => {
  const query = event.target.value.trim().toLowerCase();
  renderGrid(drivers.filter((d) =>
    d.name.toLowerCase().includes(query) || d.team.toLowerCase().includes(query)
  ));
});

$("retry-button").addEventListener("click", loadDrivers);
loadDrivers();
