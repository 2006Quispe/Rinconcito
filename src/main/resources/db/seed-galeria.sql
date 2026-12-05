-- Fotos de ejemplo para la pagina Galeria (rutas dentro de static/img).
-- Ejecutar en MySQL Workbench con rinconcito_db seleccionada.
-- Se puede repetir: borra primero las fotos de ejemplo (rutas que empiezan con /img/).
-- No toca las fotos subidas desde el panel (esas usan otra ruta).

USE rinconcito_db;

DELETE FROM galeria WHERE ruta_imagen LIKE '/img/%';

INSERT INTO galeria (titulo, descripcion, ruta_imagen, fecha_publicacion, estado) VALUES
('El local de Carapongo',      'Vista del campo, los techos de paja y el escenario.',            '/img/nosotros/aerea-local.jpg',       NOW() - INTERVAL 1  MINUTE, 'ACTIVO'),
('Jardín y escenario',         'Amplio césped frente al escenario del Almuerzo Show.',           '/img/nosotros/escenario-jardin.jpg',  NOW() - INTERVAL 2  MINUTE, 'ACTIVO'),
('Pachamanca',                 'Carnes y tubérculos cocidos al horno de tierra.',                '/img/pachamanca-expericencias.jpg',   NOW() - INTERVAL 3  MINUTE, 'ACTIVO'),
('Cascada con vasijas de barro','Un rincón decorado con piedra, plantas y vasijas de barro.',   '/img/nosotros/cascada.jpg',           NOW() - INTERVAL 4  MINUTE, 'ACTIVO'),
('Platos de la casa',          'Platos tradicionales servidos con papas y ensalada.',            '/img/nosotros/platos-casa.jpg',       NOW() - INTERVAL 5  MINUTE, 'ACTIVO'),
('Chicharrón de cerdo',        'Con camote y ensalada criolla.',                                 '/img/chicarron.jpg',                  NOW() - INTERVAL 6  MINUTE, 'ACTIVO'),
('Zona de juegos infantiles',  'Juegos inflables y espacio al aire libre para los más pequeños.','/img/nosotros/juegos-infantiles.jpg', NOW() - INTERVAL 7  MINUTE, 'ACTIVO'),
('Carnes a la brasa',          'Carnes a la parrilla junto a ollas de barro.',                   '/img/nosotros/parrilla-barro.jpg',    NOW() - INTERVAL 8  MINUTE, 'ACTIVO'),
('Sabores de la sierra',       'Arroz verde con carnes y ensalada de cebolla.',                  '/img/nosotros/platos-verdes.jpg',     NOW() - INTERVAL 9  MINUTE, 'ACTIVO'),
('Escenario del show',         'Escenario donde se presentan los artistas.',                     '/img/nosotros/estrado-show.jpg',      NOW() - INTERVAL 10 MINUTE, 'ACTIVO'),
('Caja china',                 'Plato de caja china con choclo y ensalada.',                     '/img/caja-china.jpg',                 NOW() - INTERVAL 11 MINUTE, 'ACTIVO'),
('Salón interior',             'Mesas con tejidos andinos en el salón del restaurante.',         '/img/nosotros/salon-interior.jpg',    NOW() - INTERVAL 12 MINUTE, 'ACTIVO'),
('Nuestro equipo de sala',     'Atención y platos recién servidos.',                             '/img/nosotros/equipo-sala.jpg',       NOW() - INTERVAL 13 MINUTE, 'ACTIVO');

SELECT id_imagen, titulo, ruta_imagen, estado FROM galeria ORDER BY fecha_publicacion DESC;
