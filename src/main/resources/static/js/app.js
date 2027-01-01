const circuit = document.getElementById("circuit-path");
const dot = document.querySelector(".track-dot");
const halo = document.querySelector(".track-dot-halo");

if (circuit && dot && halo) {
    const length = circuit.getTotalLength();
    const lapTime = 10000;

    function moveDot(now) {
        const progress = (now % lapTime) / lapTime;
        const point = circuit.getPointAtLength((1 - progress) * length);

        dot.setAttribute("cx", point.x);
        dot.setAttribute("cy", point.y);
        halo.setAttribute("cx", point.x);
        halo.setAttribute("cy", point.y);

        requestAnimationFrame(moveDot);
    }

    requestAnimationFrame((now) => {
        moveDot(now);

        dot.classList.add("is-ready");
        halo.classList.add("is-ready");
    });

}

