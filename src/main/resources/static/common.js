const $ = (id) => document.getElementById(id);

function esc(value) {
  const div = document.createElement("div");
  div.textContent = value;
  return div.innerHTML;
}

const TEAM_COLORS = {
  "Red Bull": "#3671c6",
  "Ferrari": "#e8002d",
  "Mercedes": "#27f4d2",
  "McLaren": "#ff8000",
  "Aston Martin": "#229971",
  "Alpine F1 Team": "#ff87bc",
  "Williams": "#64c4ff",
  "RB F1 Team": "#6692ff",
  "Haas F1 Team": "#b6babd",
  "Audi": "#f50537",
  "Cadillac F1 Team": "#c9c9d1",
};

function teamNotch(team, extraClasses) {
  const color = TEAM_COLORS[team] || "#898990";
  return `<span class="absolute left-0 w-[3px] ${extraClasses}" style="background:${color}" aria-hidden="true"></span>`;
}
