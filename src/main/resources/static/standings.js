let drivers = [];

function showState(state) {
  $("loading-state").hidden = state !== "loading";
  $("error-state").hidden = state !== "error";
  $("standings-content").hidden = state !== "content";
  $("main").setAttribute("aria-busy", state === "loading");
}

async function loadStandings() {
  showState("loading");
  try {
    const response = await fetch("/api/standings/current");
    if (!response.ok) throw new Error("Server answered " + response.status);

    const standings = await response.json();
    drivers = standings.sortedStandings;
    if (!drivers || drivers.length === 0) throw new Error("No standings are available yet.");

    $("standings-subtitle").textContent =
      `${standings.season} season, after round ${standings.round}.`;
    renderTable(drivers);
    showState("content");
  } catch (err) {
    $("error-message").textContent = err.message;
    showState("error");
  }
}

function renderTable(list) {
  $("standings-body").innerHTML = list.map((d) => `
    <tr class="border-b border-line">
      <td class="relative px-[18px] py-[15px] font-semibold">${teamNotch(d.team, "inset-y-0")}${d.position}</td>
      <td class="px-[18px] py-[15px]">${esc(d.name)}</td>
      <td class="px-[18px] py-[15px] text-muted">${esc(d.team)}</td>
      <td class="px-[18px] py-[15px]">${d.wins}</td>
      <td class="px-[18px] py-[15px] text-right font-semibold">${d.currentPoints}</td>
    </tr>
  `).join("");
}

$("driver-search").addEventListener("input", (event) => {
  const query = event.target.value.trim().toLowerCase();
  renderTable(drivers.filter((d) =>
    d.name.toLowerCase().includes(query) || d.team.toLowerCase().includes(query)
  ));
});

$("retry-button").addEventListener("click", loadStandings);
loadStandings();
