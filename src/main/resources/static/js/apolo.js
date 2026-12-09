/*
 * APOLO · JavaScript mínimo y propio (M21 y M23), sin librerías. Mejora progresiva: las pantallas siguen
 * funcionando sin este archivo, salvo los cuadros emergentes de la pantalla del caso.
 *  1) Bandeja: en celular la barra de filtros arranca plegada.
 *  2) Pantalla del caso: pestañas, cuadros <dialog>, menú ⋯ y apertura automática de lo que tenga errores.
 *  3) Plantillas: los botones de variables insertan el marcador en el asunto o en el cuerpo.
 */
(function () {
    "use strict";

    document.documentElement.classList.add("js");

    /* ---------- 1) Filtros de la bandeja ---------- */
    var filtros = document.querySelector(".filtros-plegable");
    if (filtros && window.matchMedia("(max-width: 720px)").matches) {
        filtros.removeAttribute("open");
    }

    /* ---------- 2) Pantalla del caso ---------- */
    var botonesTab = document.querySelectorAll("[data-tab]");
    var paneles = document.querySelectorAll("[data-tab-panel]");
    var claveTab = "apolo.caso.tab:" + window.location.pathname;

    function activarTab(nombre) {
        var existe = false;
        paneles.forEach(function (p) {
            var activo = p.getAttribute("data-tab-panel") === nombre;
            p.classList.toggle("activa", activo);
            existe = existe || activo;
        });
        if (!existe) {
            return;
        }
        botonesTab.forEach(function (b) {
            var activo = b.getAttribute("data-tab") === nombre;
            b.classList.toggle("activa", activo);
            b.setAttribute("aria-selected", activo ? "true" : "false");
        });
        try {
            window.sessionStorage.setItem(claveTab, nombre);
        } catch (e) { /* sin almacenamiento: no pasa nada */ }
    }

    if (botonesTab.length) {
        botonesTab.forEach(function (b) {
            b.addEventListener("click", function () {
                activarTab(b.getAttribute("data-tab"));
            });
        });

        // Tras guardar algo (POST y redirección a la misma página) se vuelve a la última pestaña.
        try {
            var misma = document.referrer && new URL(document.referrer).pathname === window.location.pathname;
            var guardada = window.sessionStorage.getItem(claveTab);
            if (misma && guardada) {
                activarTab(guardada);
            }
        } catch (e) { /* ignorar */ }

        // Un error de validación abre la pestaña donde está el campo con error.
        var errorEnTab = document.querySelector("[data-tab-panel] .error-campo");
        if (errorEnTab) {
            activarTab(errorEnTab.closest("[data-tab-panel]").getAttribute("data-tab-panel"));
        }
    }

    // Botones que llevan a una pestaña (por ejemplo, "Agregar nota interna" del menú ⋯).
    document.querySelectorAll("[data-tab-ir]").forEach(function (b) {
        b.addEventListener("click", function () {
            activarTab(b.getAttribute("data-tab-ir"));
            var menu = b.closest("details");
            if (menu) {
                menu.removeAttribute("open");
            }
            var campo = document.getElementById("notaInterna");
            if (campo && !campo.disabled) {
                campo.focus();
            }
        });
    });

    // Cuadros emergentes.
    document.querySelectorAll("[data-abrir]").forEach(function (b) {
        b.addEventListener("click", function () {
            var d = document.getElementById(b.getAttribute("data-abrir"));
            if (d && typeof d.showModal === "function" && !d.open) {
                d.showModal();
            }
            var menu = b.closest("details");
            if (menu) {
                menu.removeAttribute("open");
            }
        });
    });
    document.querySelectorAll("dialog.modal").forEach(function (d) {
        d.addEventListener("click", function (e) {
            if (e.target === d) {
                d.close();
            }
        });
    });
    document.querySelectorAll("[data-cerrar]").forEach(function (b) {
        b.addEventListener("click", function () {
            var d = b.closest("dialog");
            if (d) {
                d.close();
            }
        });
    });

    // Si un formulario de un cuadro volvió con errores, se abre ese cuadro.
    var errorEnDialogo = document.querySelector("dialog.modal .error-campo");
    if (errorEnDialogo) {
        var dlg = errorEnDialogo.closest("dialog");
        if (dlg && typeof dlg.showModal === "function") {
            dlg.showModal();
        }
    }

    // Menú ⋯: se cierra al hacer clic fuera.
    var menuAcciones = document.querySelector(".menu-acciones");
    if (menuAcciones) {
        document.addEventListener("click", function (e) {
            if (menuAcciones.open && !menuAcciones.contains(e.target)) {
                menuAcciones.removeAttribute("open");
            }
        });
    }

    /* ---------- 3) Plantillas: insertar variables ---------- */
    var variables = document.querySelectorAll("[data-insertar]");
    if (variables.length) {
        var destino = document.getElementById("cuerpo");
        ["asunto", "cuerpo"].forEach(function (id) {
            var campo = document.getElementById(id);
            if (campo) {
                campo.addEventListener("focus", function () {
                    destino = campo;
                });
            }
        });
        variables.forEach(function (b) {
            b.addEventListener("click", function () {
                if (!destino) {
                    return;
                }
                var texto = b.getAttribute("data-insertar");
                var ini = destino.selectionStart === null ? destino.value.length : destino.selectionStart;
                var fin = destino.selectionEnd === null ? ini : destino.selectionEnd;
                destino.value = destino.value.slice(0, ini) + texto + destino.value.slice(fin);
                var pos = ini + texto.length;
                destino.focus();
                destino.setSelectionRange(pos, pos);
            });
        });
    }
})();
