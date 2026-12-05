package com.rinconcito.controller;

import com.rinconcito.dto.PedidoFormDTO;
import com.rinconcito.entity.ConfiguracionRestaurante;
import com.rinconcito.entity.Pago.MetodoPago;
import com.rinconcito.entity.Pago;
import com.rinconcito.entity.Pedido.EstadoPedido;
import com.rinconcito.entity.Pedido.TipoPedido;
import com.rinconcito.entity.Pedido;
import com.rinconcito.entity.Usuario;
import com.rinconcito.repository.PedidoRepository;
import com.rinconcito.repository.UsuarioRepository;
import com.rinconcito.service.CarritoService;
import com.rinconcito.service.ConfiguracionRestauranteService;
import com.rinconcito.service.PagoPedidoService;
import com.rinconcito.service.PedidoService;
import com.rinconcito.service.correo.ColaCorreoService;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PedidoController {

    private static final String PEDIDO_DEMO_SESSION = "rinconcito.pedido.demo.codigo";

    private record CheckoutDemo(String codigo, String destinatario) {}

    @Autowired
    private ColaCorreoService colaCorreoService;

    @Value("${app.correo.habilitado:false}")
    private boolean correoHabilitado;

    @Value("${app.pedidos.pago-demo.habilitado:true}")
    private boolean pagoDemoHabilitado;

    @ModelAttribute("correoHabilitado")
    public boolean correoHabilitado() {
        return correoHabilitado;
    }

    @ModelAttribute("pagoDemoHabilitado")
    public boolean pagoDemoHabilitado() {
        return pagoDemoHabilitado;
    }


    private final PedidoService pedidoService;
    private final PagoPedidoService pagoPedidoService;
    private final CarritoService carritoService;
    private final ConfiguracionRestauranteService
            configuracionRestauranteService;
    private final UsuarioRepository usuarioRepository;

    @Autowired
    private PedidoRepository pedidoRepository;

    public PedidoController(
            PedidoService pedidoService,
            PagoPedidoService pagoPedidoService,
            CarritoService carritoService,
            ConfiguracionRestauranteService
                    configuracionRestauranteService,
            UsuarioRepository usuarioRepository
    ) {
        this.pedidoService = pedidoService;
        this.pagoPedidoService = pagoPedidoService;
        this.carritoService = carritoService;
        this.configuracionRestauranteService =
                configuracionRestauranteService;
        this.usuarioRepository = usuarioRepository;
    }

    /*
     * Muestra el formulario para seleccionar
     * Delivery o Recojo en local.
     */
    @GetMapping("/pedidos")
    public String checkout(
            Model model,
            HttpSession session,
            Authentication authentication
    ) {
        cargarDatosCheckout(
                model,
                session,
                authentication
        );

        if (carritoService.estaVacio(session)) {
            model.addAttribute(
                    "carritoVacio",
                    true
            );

            return "paginas/pedidos";
        }

        PedidoFormDTO formulario =
                new PedidoFormDTO();

        prellenarSiCliente(
                formulario,
                authentication
        );

        model.addAttribute(
                "pedidoForm",
                formulario
        );

        return "paginas/pedidos";
    }

    /*
     * Registra el pedido y redirige
     * a la pantalla de pago.
     */
    @PostMapping("/pedidos")
    public String registrar(
            @ModelAttribute("pedidoForm")
            PedidoFormDTO pedidoForm,
            Model model,
            HttpSession session,
            Authentication authentication,
            RedirectAttributes redirectAttributes
    ) {
        cargarDatosCheckout(
                model,
                session,
                authentication
        );

        model.addAttribute(
                "pedidoForm",
                pedidoForm
        );

        if (carritoService.estaVacio(session)
                && (pedidoForm.getCodigoCupon() == null || pedidoForm.getCodigoCupon().isBlank())) {
            model.addAttribute(
                    "carritoVacio",
                    true
            );

            model.addAttribute(
                    "error",
                    "Tu carrito está vacío."
            );

            return "paginas/pedidos";
        }

        try {
            Usuario cliente =
                    obtenerClienteLogueado(
                            authentication
                    );

            boolean iniciarPagoDemo = pagoDemoHabilitado
                    && (pedidoForm.getCodigoCupon() == null || pedidoForm.getCodigoCupon().isBlank());
            String destinatario = pedidoForm.getCorreo();
            if (cliente != null && (destinatario == null || destinatario.isBlank())) {
                destinatario = cliente.getCorreo();
            }
            destinatario = destinatario == null ? null : destinatario.trim();
            if (iniciarPagoDemo && !ColaCorreoService.correoValido(destinatario)) {
                throw new IllegalStateException("Ingresa un correo válido para recibir la confirmación de prueba.");
            }
            pedidoForm.setCorreo(destinatario);

            Pedido pedido =
                    pedidoService.crearPedido(
                            pedidoForm,
                            carritoService.obtenerItems(
                                    session
                            ),
                            cliente,
                            iniciarPagoDemo
                    );

            if (iniciarPagoDemo && pagoPedidoService.esPedidoAptoParaPagoDemo(pedido)) {
                session.setAttribute(PEDIDO_DEMO_SESSION,
                        new CheckoutDemo(pedido.getCodigoPedido(), destinatario));
                carritoService.vaciar(session);
                return "redirect:/pedidos/pago-demo";
            }

            redirectAttributes.addFlashAttribute(
                    "exito",
                    mensajePedidoRegistrado(pedido)
            );

            return "redirect:/pedidos/pago?codigo="
                    + pedido.getCodigoPedido();

        } catch (IllegalStateException e) {
            model.addAttribute(
                    "error",
                    e.getMessage()
            );

            return "paginas/pedidos";
        }
    }

    /*
     * Muestra la pantalla de pago.
     */
    @GetMapping("/pedidos/pago")
    public String mostrarPago(
            @RequestParam(
                    value = "codigo",
                    required = false
            )
            String codigo,
            Model model
    ) {
        model.addAttribute(
                "titulo",
                "Pagar pedido"
        );
        model.addAttribute("pagoDemoHabilitado", pagoDemoHabilitado);

        if (codigo == null || codigo.isBlank()) {
            model.addAttribute(
                    "error",
                    "Indica el código de tu pedido."
            );

            return "paginas/pedidos/pago";
        }

        return pagoPedidoService
                .buscarPorCodigo(codigo.trim())
                .map(pedido -> {

                    inicializarPedido(pedido);
                    model.addAttribute("estadoCorreo",
                            colaCorreoService.estadoConfirmacion("PEDIDO", pedido.getIdPedido()));

                    model.addAttribute(
                            "pedido",
                            pedido
                    );
                    model.addAttribute("pedidoDemoApto",
                            pagoDemoHabilitado && pagoPedidoService.esPedidoAptoParaPagoDemo(pedido));

                    model.addAttribute(
                            "detalles",
                            pagoPedidoService.detallesDe(
                                    pedido
                            )
                    );

                    pagoPedidoService
                            .ultimoPagoDe(pedido)
                            .ifPresent(pago ->
                                    model.addAttribute(
                                            "pago",
                                            pago
                                    )
                            );

                    ConfiguracionRestaurante configuracion =
                            configuracionRestauranteService
                                    .obtener();

                    model.addAttribute(
                            "configPago",
                            configuracion
                    );

                    model.addAttribute(
                            "mensajeTraslado",
                            mensajeEntrega(pedido)
                    );

                    if (
                            pedido.getEstado()
                                    != EstadoPedido.PENDIENTE_PAGO
                    ) {
                        model.addAttribute(
                                "info",
                                mensajeEstadoNoPago(
                                        pedido
                                )
                        );
                    }

                    return "paginas/pedidos/pago";
                })
                .orElseGet(() -> {
                    model.addAttribute(
                            "error",
                            "No se encontró un pedido "
                            + "con ese código."
                    );

                    return "paginas/pedidos/pago";
                });
    }

    @GetMapping("/pedidos/pago-demo")
    public String mostrarPagoDemo(
            @RequestParam(value = "codigo", required = false) String codigo,
            Model model,
            HttpSession session
    ) {
        model.addAttribute("titulo", "Pago de demostración");
        model.addAttribute("puedePagar", false);
        if (!pagoDemoHabilitado) {
            model.addAttribute("error", "El pago de demostración está deshabilitado.");
            return "paginas/pedidos/pago-demo";
        }
        CheckoutDemo checkout = checkoutDemoDeEstaSesion(codigo, session);
        if (checkout == null) {
            model.addAttribute("error", "La demostración solo está disponible en la sesión donde registraste este pedido.");
            return "paginas/pedidos/pago-demo";
        }
        return pagoPedidoService.buscarPorCodigo(checkout.codigo())
                .filter(pedido -> pedido.getTipoPedido() != TipoPedido.PRESENCIAL)
                .map(pedido -> {
                    model.addAttribute("pedido", pedido);
                    boolean puedePagar = pagoPedidoService.esPedidoAptoParaPagoDemo(pedido);
                    model.addAttribute("puedePagar", puedePagar);
                    model.addAttribute("puedeSimular", puedePagar);
                    model.addAttribute("pedidoPagoDemo", pedido);
                    model.addAttribute("detallesPagoDemo", pagoPedidoService.detallesDe(pedido));
                    String modalidad = pedido.getTipoPedido() == TipoPedido.DELIVERY
                            ? "Delivery · S/ " + pedido.getCostoDelivery()
                            : "Recojo en local";
                    model.addAttribute("resumenDemo", modalidad);
                    return "paginas/pedidos/pago-demo";
                })
                .orElseGet(() -> {
                    model.addAttribute("error", "No se encontró un pedido online con ese código.");
                    return "paginas/pedidos/pago-demo";
                });
    }

    @PostMapping("/pedidos/pago-demo")
    public String confirmarPagoDemo(
            @RequestParam("codigo") String codigo,
            @RequestParam("metodo") String medio,
            @RequestParam("aprobado") boolean aprobado,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        String codigoLimpio = codigo == null ? "" : codigo.trim();
        try {
            if (!pagoDemoHabilitado) {
                throw new IllegalStateException("El pago de demostración está deshabilitado.");
            }
            CheckoutDemo checkout = checkoutDemoDeEstaSesion(codigoLimpio, session);
            if (checkout == null) {
                throw new IllegalStateException("La demostración solo está disponible en la sesión donde registraste este pedido.");
            }
            if (!aprobado) {
                redirectAttributes.addFlashAttribute("error", "Pago de prueba rechazado; puedes intentarlo otra vez.");
                return "redirect:/pedidos/pago-demo?codigo=" + codigoLimpio;
            }
            Pedido pedido = pagoPedidoService.confirmarPagoDemo(codigoLimpio, checkout.destinatario(), medio);
            session.setAttribute("ultimoPedidoConfirmado", pedido.getCodigoPedido());
            session.removeAttribute(PEDIDO_DEMO_SESSION);
            redirectAttributes.addFlashAttribute("exito",
                    "Pedido confirmado en modo de demostración. No se realizó ningún cobro real ni se generaron puntos.");
            return "redirect:/pedidos/consultar?codigo=" + pedido.getCodigoPedido();
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/pedidos/pago-demo?codigo=" + codigoLimpio;
        }
    }

    private CheckoutDemo checkoutDemoDeEstaSesion(String codigo, HttpSession session) {
        Object valor = session.getAttribute(PEDIDO_DEMO_SESSION);
        if (!(valor instanceof CheckoutDemo checkout)) return null;
        if (codigo == null || codigo.isBlank()) return checkout;
        return codigo.trim().equals(checkout.codigo()) ? checkout : null;
    }

    /*
     * Recibe la captura del pago.
     */
    @PostMapping("/pedidos/pago")
    public String enviarEvidencia(
            @RequestParam("codigo")
            String codigo,

            @RequestParam("metodoPago")
            String metodoPago,

            @RequestParam(
                    value = "numeroOperacion",
                    required = false
            )
            String numeroOperacion,

            @RequestParam("captura")
            MultipartFile captura,

            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        String codigoLimpio =
                codigo != null
                        ? codigo.trim()
                        : "";

        try {
            MetodoPago metodo =
                    MetodoPago.valueOf(
                            metodoPago
                                    .trim()
                                    .toUpperCase()
                    );

            pagoPedidoService.registrarEvidencia(
                    codigoLimpio,
                    metodo,
                    numeroOperacion,
                    captura
            );

            /*
             * El carrito se vacía únicamente después
             * de enviar correctamente la evidencia.
             */
            carritoService.vaciar(session);

            redirectAttributes.addFlashAttribute(
                    "exito",
                    "Evidencia enviada correctamente. "
                    + "Caja revisará el pago."
            );

            return "redirect:/pedidos/consultar?codigo="
                    + codigoLimpio;

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    "Método de pago inválido. "
                    + "Elige Yape, Plin o "
                    + "transferencia bancaria."
            );

            return "redirect:/pedidos/pago?codigo="
                    + codigoLimpio;

        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    e.getMessage()
            );

            return "redirect:/pedidos/pago?codigo="
                    + codigoLimpio;
        }
    }

    /*
     * Consulta del estado del pedido.
     * La ruta se conserva para los enlaces
     * desde Mi cuenta.
     */
    @GetMapping("/pedidos/consultar")
    public String consultar(
            @RequestParam(
                    value = "codigo",
                    required = false
            )
            String codigo,
            Model model,
            HttpSession session
    ) {
        model.addAttribute(
                "titulo",
                "Detalle del pedido"
        );

        model.addAttribute(
                "codigoBusqueda",
                codigo
        );

        if (codigo == null || codigo.isBlank()) {
            return "paginas/pedidos/consultar";
        }

        return pagoPedidoService
                .buscarPorCodigo(codigo.trim())
                .map(pedido -> {

                    inicializarPedido(pedido);
                    model.addAttribute("estadoCorreo",
                            colaCorreoService.estadoConfirmacion("PEDIDO", pedido.getIdPedido()));

                    model.addAttribute(
                            "pedido",
                            pedido
                    );

                    if (pedido.getTokenSeguimiento() != null
                            && pedido.getCodigoPedido().equals(session.getAttribute("ultimoPedidoConfirmado"))) {
                        model.addAttribute("tokenSeguimiento", pedido.getTokenSeguimiento());
                    }

                    model.addAttribute(
                            "detalles",
                            pagoPedidoService.detallesDe(
                                    pedido
                            )
                    );

                    Pago pago =
                            pagoPedidoService
                                    .ultimoPagoDe(pedido)
                                    .orElse(null);

                    if (pago != null) {
                        model.addAttribute(
                                "pago",
                                pago
                        );
                    }

                    model.addAttribute(
                            "mensajeEstado",
                            mensajeConsulta(
                                    pedido,
                                    pago
                            )
                    );

                    model.addAttribute(
                            "mensajeTraslado",
                            mensajeEntrega(pedido)
                    );

                    return "paginas/pedidos/consultar";
                })
                .orElseGet(() -> {
                    model.addAttribute(
                            "error",
                            "No se encontró un pedido "
                            + "con ese código."
                    );

                    return "paginas/pedidos/consultar";
                });
    }

    @GetMapping("/pedidos/seguimiento/{token}")
    public String seguimiento(
            @PathVariable String token,
            Model model,
            HttpServletResponse respuesta
    ) {
        respuesta.setHeader("Cache-Control", "no-store");
        respuesta.setHeader("Referrer-Policy", "no-referrer");
        Pedido pedido = pedidoRepository.findByTokenSeguimiento(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        inicializarPedido(pedido);
        model.addAttribute("titulo", "Seguimiento del pedido");
        model.addAttribute("pedido", pedido);
        model.addAttribute("detalles", pagoPedidoService.detallesDe(pedido));
        model.addAttribute("seguimientoPrivado", true);
        model.addAttribute("mensajeEstado", mensajeConsulta(pedido,
                pagoPedidoService.ultimoPagoDe(pedido).orElse(null)));
        model.addAttribute("mensajeTraslado", mensajeEntrega(pedido));
        return "paginas/pedidos/consultar";
    }

    private void cargarDatosCheckout(
            Model model,
            HttpSession session,
            Authentication authentication
    ) {
        model.addAttribute(
                "titulo",
                "Completar pedido"
        );

        model.addAttribute(
                "items",
                carritoService.obtenerItems(session)
        );

        model.addAttribute(
                "subtotal",
                carritoService.subtotal(session)
        );

        model.addAttribute(
                "costoDelivery",
                pedidoService.getCostoDelivery()
        );

        model.addAttribute(
                "mensajeTraslado",
                pedidoService.getCostoDelivery() > 0
                        ? PedidoService.MENSAJE_TRASLADO
                                + " Se agrega una tarifa fija de S/ "
                                + pedidoService.getCostoDelivery() + "."
                        : PedidoService.MENSAJE_TRASLADO
        );

        model.addAttribute(
                "mensajeRecojo",
                PedidoService.MENSAJE_RECOJO
        );

        model.addAttribute(
                "clienteLogueado",
                esClienteLogueado(authentication)
        );
    }

    private void prellenarSiCliente(
            PedidoFormDTO formulario,
            Authentication authentication
    ) {
        Usuario cliente =
                obtenerClienteLogueado(
                        authentication
                );

        if (cliente == null) {
            return;
        }

        formulario.setDni(
                cliente.getDni()
        );

        formulario.setNombres(
                cliente.getNombres()
        );

        formulario.setApellidos(
                cliente.getApellidos()
        );

        formulario.setCorreo(cliente.getCorreo());
        formulario.setTelefono(
                cliente.getTelefono()
        );
    }

    private String mensajePedidoRegistrado(
            Pedido pedido
    ) {
        String modalidad =
                pedido.getTipoPedido()
                        == TipoPedido.RECOJO_LOCAL
                        ? "Recojo en local"
                        : "Delivery";

        return "Pedido registrado correctamente. "
                + "Modalidad: "
                + modalidad
                + ". Tu código es "
                + pedido.getCodigoPedido()
                + ". Ahora realiza el pago mediante "
                + "Yape, Plin o transferencia bancaria "
                + "y adjunta la captura.";
    }

    private String mensajeEntrega(
            Pedido pedido
    ) {
        if (
                pedido.getTipoPedido()
                        == TipoPedido.RECOJO_LOCAL
        ) {
            return PedidoService.MENSAJE_RECOJO;
        }

        if (pedido.getCostoDelivery() != null
                && pedido.getCostoDelivery() > 0) {
            return PedidoService.MENSAJE_TRASLADO
                    + " Tarifa fija cobrada: S/ "
                    + pedido.getCostoDelivery() + ".";
        }

        return PedidoService.MENSAJE_TRASLADO;
    }

    private String mensajeEstadoNoPago(
            Pedido pedido
    ) {
        return switch (pedido.getEstado()) {

            case PENDIENTE_VALIDACION ->
                    "Tu pago ya está en revisión. "
                    + "No necesitas volver a enviar "
                    + "la evidencia.";

            case CONFIRMADO ->
                    pedido.getTipoPedido()
                            == TipoPedido.RECOJO_LOCAL
                            ? "Tu pedido está confirmado "
                            + "para recojo en el local."
                            : "Tu pedido delivery está "
                            + "confirmado.";

            case CANCELADO ->
                    "Este pedido está cancelado "
                    + "y no admite pagos.";

            case FINALIZADO ->
                    "Este pedido está finalizado "
                    + "y no admite pagos.";

            default ->
                    "Este pedido no está pendiente "
                    + "de pago. Estado actual: "
                    + pedido.getEstado()
                    + ".";
        };
    }

    private String mensajeConsulta(
            Pedido pedido,
            Pago pago
    ) {
        return switch (pedido.getEstado()) {

            case PENDIENTE_PAGO -> {
                if (
                        pago != null
                                && pago.getEstado()
                                == Pago.EstadoPago.RECHAZADO
                ) {
                    String motivo =
                            pago.getObservacionValidacion()
                                    != null
                                    ? pago.getObservacionValidacion()
                                    : "Sin detalle";

                    yield "El pago fue rechazado. "
                            + "Motivo: "
                            + motivo
                            + ". Puedes enviar una "
                            + "nueva captura.";
                }

                yield "Tu pedido está pendiente "
                        + "de pago. Realiza el pago "
                        + "mediante Yape, Plin o "
                        + "transferencia bancaria.";
            }

            case PENDIENTE_VALIDACION ->
                    "Tu pago está en revisión. "
                    + "Caja validará la captura.";

            case CONFIRMADO ->
                    pedido.getTipoPedido()
                            == TipoPedido.RECOJO_LOCAL
                            ? "Tu pedido está confirmado "
                            + "para recojo en el restaurante."
                            : "Tu pedido delivery está "
                            + "confirmado. El traslado "
                            + "se coordina por separado.";

            case CANCELADO ->
                    "El pedido fue cancelado.";

            case FINALIZADO ->
                    "El pedido fue finalizado.";
        };
    }

    private void inicializarPedido(
            Pedido pedido
    ) {
        if (pedido.getCliente() != null) {
            pedido.getCliente().getNombres();
        }

        if (pedido.getDireccion() != null) {
            pedido.getDireccion().getDireccion();
        }
    }

    private boolean esClienteLogueado(
            Authentication authentication
    ) {
        return obtenerClienteLogueado(
                authentication
        ) != null;
    }

    private Usuario obtenerClienteLogueado(
            Authentication authentication
    ) {
        if (
                authentication == null
                        || !authentication.isAuthenticated()
                        || authentication
                        instanceof AnonymousAuthenticationToken
        ) {
            return null;
        }

        return usuarioRepository
                .findByCorreo(
                        authentication.getName()
                )
                .filter(usuario ->
                        usuario.getRol() != null
                                && "CLIENTE"
                                .equalsIgnoreCase(
                                        usuario.getRol()
                                                .getNombre()
                                )
                )
                .orElse(null);
    }
}
