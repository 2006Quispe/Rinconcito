/* Visor de la galeria: ampliar, navegar con flechas y cerrar con Esc. */
(function () {
    var botones = Array.prototype.slice.call(document.querySelectorAll('.gal-abrir'));
    var visor = document.getElementById('galVisor');
    if (!visor || botones.length === 0) {
        return;
    }

    var img = document.getElementById('galVisorImg');
    var pie = document.getElementById('galVisorPie');
    var actual = 0;

    function mostrar(indice) {
        actual = (indice + botones.length) % botones.length;
        var boton = botones[actual];
        var foto = boton.querySelector('img');
        var titulo = boton.getAttribute('data-titulo');
        var descripcion = boton.getAttribute('data-descripcion');

        img.src = foto.getAttribute('src');
        img.alt = foto.getAttribute('alt') || '';
        pie.textContent = '';

        if (titulo) {
            var fuerte = document.createElement('strong');
            fuerte.textContent = titulo;
            pie.appendChild(fuerte);
        }
        if (descripcion) {
            var texto = document.createElement('span');
            texto.textContent = descripcion;
            pie.appendChild(texto);
        }
    }

    function abrir(indice) {
        mostrar(indice);
        visor.hidden = false;
        document.body.classList.add('gal-sin-scroll');
        document.getElementById('galCerrar').focus();
    }

    function cerrar() {
        visor.hidden = true;
        document.body.classList.remove('gal-sin-scroll');
        img.src = '';
        botones[actual].focus();
    }

    botones.forEach(function (boton, indice) {
        boton.addEventListener('click', function () { abrir(indice); });
    });

    document.getElementById('galCerrar').addEventListener('click', cerrar);
    document.getElementById('galPrev').addEventListener('click', function () { mostrar(actual - 1); });
    document.getElementById('galNext').addEventListener('click', function () { mostrar(actual + 1); });

    visor.addEventListener('click', function (evento) {
        if (evento.target === visor) {
            cerrar();
        }
    });

    document.addEventListener('keydown', function (evento) {
        if (visor.hidden) {
            return;
        }
        if (evento.key === 'Escape') { cerrar(); }
        if (evento.key === 'ArrowLeft') { mostrar(actual - 1); }
        if (evento.key === 'ArrowRight') { mostrar(actual + 1); }
    });
})();