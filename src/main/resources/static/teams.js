function showState(state) {
  $("loading-state").hidden = state !== "loading";
  $("error-state").hidden = state !== "error";
  $("teams-content").hidden = state !== "content";
  $("main").setAttribute("aria-busy", state === "loading");
}

async function loadTeams() {
  showState("loading");
  try {
    const [teamsResponse, standingsResponse] = await Promise.all([
      fetch("/api/teams/current"),
      fetch("/api/standings/current"),
    ]);
    if (!teamsResponse.ok) throw new Error("Server answered " + teamsResponse.status);
    if (!standingsResponse.ok) throw new Error("Server answered " + standingsResponse.status);

    const teamStandings = await teamsResponse.json();
    const driverStandings = await standingsResponse.json();

    if (!teamStandings.teams || teamStandings.teams.length === 0) {
      throw new Error("No team standings are available yet.");
    }

    $("teams-subtitle").textContent =
      `${teamStandings.season} constructors’ championship, after round ${teamStandings.round}.`;
    renderTeams(teamStandings.teams, driverStandings.sortedStandings || []);
    showState("content");
  } catch (err) {
    $("error-message").textContent = err.message;
    showState("error");
  }
}

function renderTeams(teams, drivers) {
  $("teams-grid").innerHTML = teams.map((team) => {
    const teamDrivers = drivers.filter((d) => d.team === team.name);

    const driverRows = teamDrivers.map((d) => `
      <li class="flex items-center justify-between gap-3 border-t border-line py-[11px] text-[12px]">
        <span>${esc(d.name)}</span>
        <span class="tabular-nums text-muted">${d.currentPoints} pts</span>
      </li>
    `).join("");

    return `
      <article class="relative overflow-hidden rounded-[5px] border border-line bg-[#ffffff02] p-6 pl-7">
        ${teamNotch(team.name, "inset-y-0")}
        <div class="flex items-start justify-between gap-3">
          <span class="font-display text-[34px] leading-none font-semibold">${team.position}</span>
          <span class="text-[10px] tracking-[1px] text-[#85858f]">${esc(team.nationality.toUpperCase())}</span>
        </div>
        <h2 class="mt-6 text-[19px] font-semibold tracking-[-.3px]">${esc(team.name)}</h2>
        <p class="mt-1 mb-5 text-[12px] text-muted tabular-nums">${team.points} pts · ${team.wins} ${team.wins === 1 ? "win" : "wins"}</p>
        <ul>${driverRows}</ul>
      </article>
    `;
  }).join("");
}

$("retry-button").addEventListener("click", loadTeams);
loadTeams();
