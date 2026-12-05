/*
 * Campana de notificaciones (M20, CU-00-HU-04). JavaScript propio y mínimo, sin librerías.
 * Mejora progresiva: la campana funciona sin este archivo (el <details> abre el panel y "Ver todas" lleva al
 * historial). Con el archivo, además: cierra el panel al hacer clic fuera y refresca el contador cada 30 s
 * leyendo GET /notificaciones/resumen (JSON). No cambia datos: las acciones de marcar leída siguen siendo POST
 * con su token CSRF desde los formularios del panel.
 */
(function () {
    "use strict";

    var campana = document.getElementById("campana");
    if (!campana) {
        return;
    }

    // Cierra el panel al hacer clic fuera de la campana.
    document.addEventListener("click", function (evento) {
        if (campana.open && !campana.contains(evento.target)) {
            campana.open = false;
        }
    });

    var contador = campana.querySelector("[data-campana-contador]");

    function pintarContador(noLeidas) {
        if (!contador) {
            return;
        }
        contador.textContent = String(noLeidas);
        contador.classList.toggle("oculto", !(noLeidas > 0));
    }

    function refrescar() {
        fetch("/notificaciones/resumen", { headers: { "Accept": "application/json" }, credentials: "same-origin" })
            .then(function (respuesta) {
                return respuesta.ok ? respuesta.json() : null;
            })
            .then(function (datos) {
                if (datos && typeof datos.noLeidas === "number") {
                    pintarContador(datos.noLeidas);
                }
            })
            .catch(function () {
                /* Silencioso: si falla la red, el contador se queda con el último valor pintado por el servidor. */
            });
    }

    // Refresca cada 30 segundos.
    setInterval(refrescar, 30000);
})();
