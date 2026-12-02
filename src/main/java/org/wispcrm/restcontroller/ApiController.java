package org.wispcrm.restcontroller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.wispcrm.daos.ClienteDao;
import org.wispcrm.daos.DireccionIpDao;
import org.wispcrm.daos.InterfaceFacturas;
import org.wispcrm.daos.InterfacePagos;
import org.wispcrm.modelo.red.DireccionIp;
import org.wispcrm.interfaces.PlanInterface;
import org.wispcrm.interfaces.ProfileInterface;
import org.wispcrm.mikrotik.Funciones;
import org.wispcrm.mikrotik.MikrotikGateway;
import org.wispcrm.interfaces.OrdenInterface;
import org.wispcrm.modelo.clientes.Cliente;
import org.wispcrm.modelo.clientes.ClienteDTO;
import org.wispcrm.modelo.clientes.EditarClienteDTO;
import org.wispcrm.modelo.clientes.EstadoCliente;
import org.wispcrm.modelo.facturas.DeudorDTO;
import org.wispcrm.modelo.facturas.FacturaDto;
import org.wispcrm.modelo.facturas.ResumenFacturasDTO;
import org.wispcrm.modelo.ordenes.EstadoOrden;
import org.wispcrm.modelo.ordenes.Operario;
import org.wispcrm.modelo.ordenes.Orden;
import org.wispcrm.modelo.ordenes.TipoOrden;
import org.wispcrm.modelo.pagos.PagoDTO;
import org.wispcrm.modelo.pagos.PagoMensualDTO;
import org.wispcrm.modelo.planes.Plan;
import org.wispcrm.modelo.profiles.Profile;
import org.wispcrm.services.ClienteServiceImpl;
import org.wispcrm.services.WhatsappMessageService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ApiController {

    private final ClienteDao clienteDao;
    private final ClienteServiceImpl clienteService;
    private final InterfaceFacturas facturaDao;
    private final InterfacePagos pagosDao;
    private final PlanInterface planService;
    private final ProfileInterface profileService;
    private final MikrotikGateway funciones;
    private final WhatsappMessageService whatsappService;
    private final OrdenInterface ordenService;
    private final DireccionIpDao direccionIpDao;

    @org.springframework.beans.factory.annotation.Value("${sysred.notification.suspensionNotify}")
    private boolean suspensionNotify;

    // ==================== HELPERS ====================

    private ResponseEntity<Map<String, String>> ok(String action, String message) {
        log.info("[{}] {}", action, message);
        return ResponseEntity.ok(Map.of("status", "ok", "message", message));
    }

    private ResponseEntity<Map<String, String>> badRequest(String action, String message) {
        log.warn("[{}] {}", action, message);
        return ResponseEntity.badRequest().body(Map.of("status", "error", "message", message));
    }

    private ResponseEntity<Map<String, String>> error(String action, String message, Exception e) {
        log.error("[{}] {} - {}", action, message, e.getMessage(), e);
        return ResponseEntity.internalServerError().body(Map.of("status", "error", "message", message));
    }

    // ==================== AUTH ====================

    @GetMapping("/me")
    public ResponseEntity<Map<String, String>> currentUser(Authentication auth) {
        Map<String, String> user = new HashMap<>();
        user.put("username", auth != null ? auth.getName() : "anonymous");
        user.put("role", auth != null ? auth.getAuthorities().iterator().next().getAuthority() : "");
        return ResponseEntity.ok(user);
    }

    // ==================== DASHBOARD ====================

    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> dashboard() {
        CompletableFuture<Long> clientesFuture = CompletableFuture.supplyAsync(clienteDao::totalClientesActivos);
        CompletableFuture<Long> inactivosFuture = CompletableFuture.supplyAsync(clienteDao::totalClientesInactivos);
        CompletableFuture<Long> suspendidosFuture = CompletableFuture.supplyAsync(clienteDao::totalClientesSuspendidos);
        CompletableFuture<Long> pendientesFuture = CompletableFuture.supplyAsync(facturaDao::totalFacturasPendientesMes);
        CompletableFuture<Long> cantidadFuture = CompletableFuture.supplyAsync(facturaDao::totalCantidadFacturasMes);
        CompletableFuture<Long> recaudadoFuture = CompletableFuture.supplyAsync(pagosDao::pagadas);
        CompletableFuture<List<PagoDTO>> ultimosPagosFuture = CompletableFuture.supplyAsync(
                () -> pagosDao.findLastTenPagos(PageRequest.of(0, 5)));
        CompletableFuture<List<FacturaDto>> morososFuture = CompletableFuture.supplyAsync(
                facturaDao::listadoFacturasPendientes);
        CompletableFuture<List<DeudorDTO>> deudoresFuture = CompletableFuture.supplyAsync(
                facturaDao::topDeudores);
        CompletableFuture<Long> clientesNuevosFuture = CompletableFuture.supplyAsync(clienteDao::clientesNuevosMes);
        CompletableFuture<Long> ingresoEsperadoFuture = CompletableFuture.supplyAsync(clienteDao::ingresoEsperado);
        CompletableFuture<Long> clientesConDeudaFuture = CompletableFuture.supplyAsync(facturaDao::clientesConDeuda);

        java.util.Calendar semana = java.util.Calendar.getInstance();
        semana.add(java.util.Calendar.DAY_OF_MONTH, 7);
        CompletableFuture<List<FacturaDto>> porVencerFuture = CompletableFuture.supplyAsync(
                () -> facturaDao.facturasPorVencer(semana.getTime()));

        CompletableFuture.allOf(clientesFuture, inactivosFuture, suspendidosFuture,
                pendientesFuture, cantidadFuture, recaudadoFuture,
                ultimosPagosFuture, morososFuture, deudoresFuture,
                clientesNuevosFuture, ingresoEsperadoFuture, clientesConDeudaFuture, porVencerFuture).join();

        List<FacturaDto> morosos = morososFuture.join().stream()
                .sorted((a, b) -> Integer.compare(b.getMora(), a.getMora()))
                .limit(10)
                .collect(java.util.stream.Collectors.toList());

        Map<String, Object> data = new HashMap<>();
        data.put("clientesActivos", clientesFuture.join());
        data.put("clientesInactivos", inactivosFuture.join());
        data.put("clientesSuspendidos", suspendidosFuture.join());
        data.put("pendientesMes", pendientesFuture.join());
        data.put("cantidadPendientesMes", cantidadFuture.join());
        data.put("recaudadoMes", recaudadoFuture.join());
        data.put("ultimosPagos", ultimosPagosFuture.join());
        data.put("topMorosos", morosos);
        data.put("topDeudores", deudoresFuture.join().stream().limit(10).collect(java.util.stream.Collectors.toList()));
        data.put("clientesNuevosMes", clientesNuevosFuture.join());
        data.put("ingresoEsperado", ingresoEsperadoFuture.join());
        data.put("clientesConDeuda", clientesConDeudaFuture.join());
        data.put("porVencer", porVencerFuture.join().stream().limit(10).collect(java.util.stream.Collectors.toList()));
        return ResponseEntity.ok(data);
    }

    // ==================== CLIENTES ====================

    @GetMapping("/clientes")
    public ResponseEntity<List<ClienteDTO>> listarClientes() {
        return ResponseEntity.ok(clienteDao.lista());
    }

    @GetMapping("/clientes/{id}")
    public ResponseEntity<EditarClienteDTO> getCliente(@PathVariable int id) {
        return ResponseEntity.ok(clienteService.clienteDTOById(id));
    }

    @PostMapping("/clientes")
    public ResponseEntity<Map<String, String>> saveCliente(@RequestBody EditarClienteDTO dto) {
        String action = dto.getId() == null || dto.getId() == 0 ? "CREAR_CLIENTE" : "EDITAR_CLIENTE";
        try {
            Integer id = dto.getId();
            boolean esNuevo = (id == null || id == 0);

            if (dto.getIdentificacion() != null) {
                clienteDao.findFirstClienteByIdentificacion(dto.getIdentificacion())
                        .filter(c -> esNuevo || c.getId() != id)
                        .ifPresent(c -> { throw new IllegalArgumentException("Ya existe un cliente con la identificación " + dto.getIdentificacion()); });
            }
            if (dto.getEmail() != null && !dto.getEmail().isEmpty()) {
                clienteDao.findFirstClienteByEmail(dto.getEmail())
                        .filter(c -> esNuevo || c.getId() != id)
                        .ifPresent(c -> { throw new IllegalArgumentException("Ya existe un cliente con el email " + dto.getEmail()); });
            }

            Cliente cliente = clienteService.toCliente(dto);
            clienteService.save(cliente);

            // Marcar IP como no disponible al asignar a cliente
            if (dto.getIpAddress() != null && !dto.getIpAddress().isBlank()) {
                direccionIpDao.findByIp(dto.getIpAddress()).ifPresent(ip -> {
                    ip.setDisponible(false);
                    direccionIpDao.save(ip);
                });
            }

            // MikroTik
            String mikrotikMsg = "";
            if (cliente.getPppoeUser() != null && !cliente.getPppoeUser().isBlank()) {
                if (cliente.getProfileId() == null) {
                    mikrotikMsg = " (PPPoE omitido: sin profile asignado)";
                } else if (cliente.getIpAddress() == null || cliente.getIpAddress().isBlank()) {
                    mikrotikMsg = " (PPPoE omitido: sin IP asignada)";
                } else {
                    try {
                        org.wispcrm.modelo.profiles.Profile profile = profileService.findOne(cliente.getProfileId());
                        if (esNuevo) {
                            funciones.addPPPoE(profile, cliente);
                            mikrotikMsg = " (PPPoE creado en MikroTik)";
                        } else {
                            funciones.updatePPPoE(profile, cliente);
                            mikrotikMsg = " (PPPoE actualizado en MikroTik)";
                        }
                    } catch (Exception e) {
                        mikrotikMsg = " (PPPoE no sincronizado en MikroTik: " + e.getMessage() + ")";
                        log.error("[{}] Error MikroTik para {}: {}", action, cliente.getPppoeUser(), e.getMessage());
                    }
                }
            }

            return ok(action, "Cliente " + dto.getNombres() + " guardado" + mikrotikMsg);
        } catch (IllegalArgumentException e) {
            return badRequest(action, e.getMessage());
        } catch (Exception e) {
            return error(action, "Error al guardar cliente", e);
        }
    }

    @DeleteMapping("/clientes/{id}")
    public ResponseEntity<Map<String, String>> eliminarCliente(@PathVariable int id) {
        try {
            Cliente cliente = clienteService.findById(id);
            // Liberar IP al desactivar cliente
            if (cliente.getIpAddress() != null && !cliente.getIpAddress().isBlank()) {
                direccionIpDao.findByIp(cliente.getIpAddress()).ifPresent(ip -> {
                    ip.setDisponible(true);
                    direccionIpDao.save(ip);
                });
            }
            cliente.setEstado(EstadoCliente.INACTIVO);
            clienteService.save(cliente);
            return ok("DESACTIVAR_CLIENTE", "Cliente " + cliente.getNombres() + " desactivado");
        } catch (Exception e) {
            return error("DESACTIVAR_CLIENTE", "Error al desactivar cliente " + id, e);
        }
    }

    @PutMapping("/clientes/{id}/reactivar")
    public ResponseEntity<Map<String, String>> reactivarCliente(@PathVariable int id) {
        try {
            Cliente cliente = clienteService.findById(id);
            String nombres = cliente.getNombres() + " " + cliente.getApellidos();
            cliente.setEstado(EstadoCliente.ACTIVO);
            clienteService.save(cliente);
            String mikrotikMsg = "";
            try {
                funciones.reactivateEnMikrotik(cliente);
                mikrotikMsg = " | MikroTik: removido de Morosos";
            } catch (Exception e) {
                mikrotikMsg = " | MikroTik NO disponible: " + e.getMessage();
                log.warn("[REACTIVAR_CLIENTE] MikroTik no disponible para {}: {}", nombres, e.getMessage());
            }
            if (suspensionNotify) {
                whatsappService.sendSimpleMessageWasenderapi(cliente.getTelefono(),
                        "\u2705 *Servicio Reactivado*\n\nEstimado(a) " + nombres
                        + ",\n\nSu servicio de internet ha sido *reactivado*.\n\nGracias por su pago.\n\nAtt. SYSRED");
                whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID,
                        "\u2705 *Servicio reactivado:* " + nombres + " | IP: " + cliente.getIpAddress() + mikrotikMsg);
            }
            return ok("REACTIVAR_CLIENTE", nombres + " reactivado" + mikrotikMsg);
        } catch (Exception e) {
            return error("REACTIVAR_CLIENTE", "Error al reactivar cliente " + id, e);
        }
    }

    @PutMapping("/clientes/{id}/reactivar-forzado")
    public ResponseEntity<Map<String, String>> reactivarForzado(@PathVariable int id) {
        try {
            Cliente cliente = clienteService.findById(id);
            String nombres = cliente.getNombres() + " " + cliente.getApellidos();
            cliente.setEstado(EstadoCliente.ACTIVO);
            clienteService.save(cliente);
            String mikrotikMsg = "";
            try {
                funciones.reactivateEnMikrotik(cliente);
                mikrotikMsg = " | MikroTik: removido de Morosos";
            } catch (Exception e) {
                mikrotikMsg = " | MikroTik NO disponible: " + e.getMessage();
                log.warn("[REACTIVAR_FORZADO] MikroTik no disponible para {}: {}", nombres, e.getMessage());
            }
            return ok("REACTIVAR_FORZADO", nombres + " reactivado sin pago (forzado)" + mikrotikMsg);
        } catch (Exception e) {
            return error("REACTIVAR_FORZADO", "Error al reactivar cliente " + id, e);
        }
    }

    private static final String WHATSAPP_GROUP_ID = org.wispcrm.utils.ConstantMensaje.WHATSAPP_GROUP_ID;

    @PutMapping("/clientes/{id}/suspender")
    public ResponseEntity<Map<String, String>> suspenderCliente(@PathVariable int id) {
        try {
            Cliente cliente = clienteService.findById(id);
            String nombres = cliente.getNombres() + " " + cliente.getApellidos();

            if (cliente.getIpAddress() == null || cliente.getIpAddress().isBlank()) {
                return badRequest("SUSPENDER_CLIENTE", "Cliente " + nombres + " no tiene IP asignada, no se puede suspender");
            }

            List<FacturaDto> pendientes = facturaDao.facturasPendientesByCliente(id);

            if (pendientes.isEmpty()) {
                return badRequest("SUSPENDER_CLIENTE", "Cliente " + nombres + " no tiene facturas pendientes");
            }

            double total = pendientes.stream().mapToDouble(FacturaDto::getValorFactura).sum();
            String detalle = buildDetalleFacturas(pendientes);
            String deudaStr = "$" + String.format("%,.0f", total);

            // Intentar suspender en MikroTik
            boolean mikrotikOk = false;
            try {
                funciones.suspender(cliente);
                mikrotikOk = true;
                log.info("[SUSPENDER_CLIENTE] MikroTik: IP {} agregada a Morosos para {}", cliente.getIpAddress(), nombres);
            } catch (Exception e) {
                log.error("[SUSPENDER_CLIENTE] MikroTik NO disponible | Host: {} | Cliente: {} | IP: {} | Error: {}",
                        funciones.getHost(), nombres, cliente.getIpAddress(), e.getMessage());
            }

            if (mikrotikOk) {
                // Suspender en BD + notificar suspensión
                cliente.setEstado(EstadoCliente.SUSPENDIDO);
                clienteService.save(cliente);

                String msgCliente = "\u26A0\uFE0F *AVISO DE SUSPENSI\u00d3N*\n\n"
                        + "Estimado(a) " + nombres + ",\n\n"
                        + "Su servicio de internet ha sido *suspendido* por las siguientes facturas pendientes:\n\n"
                        + detalle + "\n\uD83D\uDCB0 *Total adeudado: " + deudaStr + "*\n\n"
                        + "Para reactivar su servicio, realice el pago y comun\u00edquese con nosotros."
                        + org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO + "\nAtt. SYSRED";
                if (suspensionNotify) {
                    whatsappService.sendSimpleMessageWasenderapi(cliente.getTelefono(), msgCliente);
                    whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID,
                            "\uD83D\uDEAB *Servicio suspendido:* " + nombres + " | Deuda: " + deudaStr + " | IP: " + cliente.getIpAddress());
                } else {
                    log.info("[SUSPENDER_CLIENTE] Notificacion desactivada, no se envio WhatsApp a {}", nombres);
                }

                return ok("SUSPENDER_CLIENTE", nombres + " suspendido en MikroTik" + (suspensionNotify ? " y notificado" : " (sin notificar)") + " (deuda: " + deudaStr + ")");
            } else {
                // MikroTik no disponible: solo enviar aviso de cobro, NO suspender
                String msgAviso = "\u26A0\uFE0F *AVISO DE COBRO*\n\n"
                        + "Estimado(a) " + nombres + ",\n\n"
                        + "Le recordamos que tiene las siguientes facturas pendientes:\n\n"
                        + detalle + "\n\uD83D\uDCB0 *Total adeudado: " + deudaStr + "*\n\n"
                        + "Si no realiza el pago, su servicio ser\u00e1 *suspendido*."
                        + org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO + "\nAtt. SYSRED";
                if (suspensionNotify) {
                    whatsappService.sendSimpleMessageWasenderapi(cliente.getTelefono(), msgAviso);
                    whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID,
                            "\u26A0\uFE0F Aviso de cobro enviado a: " + nombres + " | Deuda: " + deudaStr + " | MikroTik NO disponible");
                } else {
                    log.info("[SUSPENDER_CLIENTE] Notificacion desactivada, no se envio aviso de cobro a {}", nombres);
                }

                return badRequest("SUSPENDER_CLIENTE",
                        "MikroTik no disponible." + (suspensionNotify ? " Se envio aviso de cobro a " + nombres : "") + " NO se suspendio el servicio");
            }
        } catch (Exception e) {
            return error("SUSPENDER_CLIENTE", "Error al suspender cliente " + id, e);
        }
    }

    private String buildDetalleFacturas(List<FacturaDto> facturas) {
        StringBuilder sb = new StringBuilder();
        for (FacturaDto f : facturas) {
            sb.append("  \u2022 Factura #").append(f.getIdFactura())
              .append(" - $").append(String.format("%,.0f", f.getValorFactura()));
            if (f.getMora() > 0) sb.append(" (").append(f.getMora()).append(" d\u00edas de mora)");
            sb.append("\n");
        }
        return sb.toString();
    }

    // ==================== FACTURAS ====================

    @PostMapping("/facturas/cliente/{clienteId}")
    public ResponseEntity<Map<String, String>> facturarCliente(@PathVariable int clienteId) {
        try {
            Cliente cliente = clienteService.findById(clienteId);
            String nombres = cliente.getNombres() + " " + cliente.getApellidos();

            java.util.Calendar venc = java.util.Calendar.getInstance();
            venc.set(java.util.Calendar.DAY_OF_MONTH, cliente.getDiapago());

            org.wispcrm.modelo.facturas.Factura factura = new org.wispcrm.modelo.facturas.Factura();
            factura.setCliente(cliente);
            factura.setFechapago(venc.getTime());
            factura.setFechavencimiento(venc.getTime());
            factura.setValor(cliente.getPlanes().getPrecio());
            factura.setNotificacion(0);
            factura.setPeriodo(java.time.LocalDate.now().getMonthValue());
            facturaDao.save(factura);

            String msg = String.format(
                "\uD83D\uDCCB *Nueva Factura Generada*\n\n" +
                "Estimado(a) %s,\n\n" +
                "Se ha generado su factura #%d por valor de *$%s*.\n" +
                "Fecha l\u00edmite de pago: *%s*\n\n" +
                "Realice su pago a trav\u00e9s de:%s\nAtt. SYSRED",
                nombres,
                factura.getId(),
                String.format("%,.0f", factura.getValor()),
                new java.text.SimpleDateFormat("dd/MM/yyyy").format(venc.getTime()),
                org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO
            );
            whatsappService.sendSimpleMessageWasenderapi(cliente.getTelefono(), msg);

            return ok("FACTURAR_CLIENTE", "Factura #" + factura.getId() + " generada y notificada a " + nombres);
        } catch (Exception e) {
            return error("FACTURAR_CLIENTE", "Error al facturar cliente " + clienteId, e);
        }
    }

    @PostMapping("/facturas/lote")
    public ResponseEntity<Map<String, Object>> facturarEnLote() {
        try {
            java.time.LocalDate now = java.time.LocalDate.now();
            int dia = now.getDayOfMonth();
            int diaInicio, diaFin;

            if (dia <= 10) { diaInicio = 1; diaFin = 10; }
            else if (dia <= 20) { diaInicio = 11; diaFin = 20; }
            else { diaInicio = 21; diaFin = 31; }

            List<Cliente> clientes = clienteDao.findByDiapagoBetween(diaInicio, diaFin).stream()
                    .filter(c -> c.getEstado() == EstadoCliente.ACTIVO)
                    .collect(java.util.stream.Collectors.toList());

            int generadas = 0, omitidas = 0;
            java.util.List<String[]> mensajesWsp = new java.util.ArrayList<>();
            java.util.List<String> nombresGenerados = new java.util.ArrayList<>();
            for (Cliente cliente : clientes) {
                if (facturaDao.countFacturaClienteMesActual(cliente.getId()) > 0) {
                    omitidas++;
                    continue;
                }
                java.util.Calendar venc = java.util.Calendar.getInstance();
                venc.set(java.util.Calendar.DAY_OF_MONTH, cliente.getDiapago());
                org.wispcrm.modelo.facturas.Factura factura = new org.wispcrm.modelo.facturas.Factura();
                factura.setCliente(cliente);
                factura.setFechapago(venc.getTime());
                factura.setFechavencimiento(venc.getTime());
                factura.setValor(cliente.getPlanes().getPrecio());
                factura.setNotificacion(0);
                factura.setPeriodo(now.getMonthValue());
                facturaDao.save(factura);
                generadas++;

                String msg = String.format(
                    "\uD83D\uDCCB *Nueva Factura Generada*\n\n" +
                    "Estimado(a) %s,\n\n" +
                    "Se ha generado su factura #%d por valor de *$%s*.\n" +
                    "Fecha l\u00edmite de pago: *%s*\n\n" +
                    "Realice su pago a trav\u00e9s de:%s\nAtt. SYSRED",
                    cliente.getNombres() + " " + cliente.getApellidos(),
                    factura.getId(),
                    String.format("%,.0f", factura.getValor()),
                    new java.text.SimpleDateFormat("dd/MM/yyyy").format(venc.getTime()),
                    org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO
                );
                mensajesWsp.add(new String[]{ cliente.getTelefono(), msg });
                nombresGenerados.add(cliente.getNombres() + " " + cliente.getApellidos()
                        + " - $" + String.format("%,.0f", factura.getValor()));
            }

            // Fire and forget: enviar todos los WhatsApp en background
            if (!mensajesWsp.isEmpty()) {
                whatsappService.sendBatchMessages(mensajesWsp);

                // Resumen al grupo
                StringBuilder resumen = new StringBuilder();
                resumen.append("\uD83D\uDCCB *Facturaci\u00f3n en Lote*\n");
                resumen.append("\uD83D\uDCC5 Rango: d\u00edas ").append(diaInicio).append("-").append(diaFin).append("\n");
                resumen.append("\u2705 Generadas: ").append(generadas).append(" | \u23ED Omitidas: ").append(omitidas).append("\n\n");
                nombresGenerados.forEach(n -> resumen.append("  \u2022 ").append(n).append("\n"));
                whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID, resumen.toString());
            }

            log.info("[FACTURAR_LOTE] Rango dias {}-{} | Clientes: {} | Generadas: {} | Omitidas: {}",
                    diaInicio, diaFin, clientes.size(), generadas, omitidas);

            String[] meses = {"Enero","Febrero","Marzo","Abril","Mayo","Junio","Julio","Agosto","Septiembre","Octubre","Noviembre","Diciembre"};
            String periodoStr = meses[now.getMonthValue() - 1] + " " + now.getYear();

            Map<String, Object> result = new HashMap<>();
            result.put("status", "ok");
            result.put("message", "Facturación completada: " + generadas + " generadas, " + omitidas + " omitidas (ya facturadas)");
            result.put("generadas", generadas);
            result.put("omitidas", omitidas);
            result.put("total", clientes.size());
            result.put("periodo", periodoStr);
            result.put("rangoDias", "Días " + diaInicio + " - " + diaFin);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("status", "error", "message", "Error en facturación: " + e.getMessage()));
        }
    }

    @GetMapping("/facturas")
    public ResponseEntity<List<FacturaDto>> listarFacturas() {
        return ResponseEntity.ok(facturaDao.listadoFacturasPendientes());
    }

    @GetMapping("/facturas/resumen")
    public ResponseEntity<ResumenFacturasDTO> resumenFacturas() {
        return ResponseEntity.ok(facturaDao.getResumenFacturasMes());
    }

    @org.springframework.transaction.annotation.Transactional
    @DeleteMapping("/facturas/{id}")
    public ResponseEntity<Map<String, String>> eliminarFactura(@PathVariable int id) {
        try {
            org.wispcrm.modelo.facturas.Factura factura = facturaDao.findById(id).orElse(null);
            if (factura == null) return badRequest("ELIMINAR_FACTURA", "Factura " + id + " no encontrada");
            facturaDao.delete(factura);
            return ok("ELIMINAR_FACTURA", "Factura #" + id + " eliminada");
        } catch (Exception e) {
            return error("ELIMINAR_FACTURA", "Error al eliminar factura " + id, e);
        }
    }

    @org.springframework.transaction.annotation.Transactional
    @PutMapping("/facturas/{id}/pagar")
    public ResponseEntity<Map<String, String>> pagarFactura(@PathVariable int id, Authentication auth) {
        try {
            org.wispcrm.modelo.facturas.Factura factura = facturaDao.findById(id).orElse(null);
            if (factura == null) return badRequest("PAGAR_FACTURA", "Factura " + id + " no encontrada");
            factura.setEstado(false);
            facturaDao.save(factura);
            pagosDao.save(org.wispcrm.modelo.pagos.Pago.builder().pago(factura.getValor()).saldo(0).factura(factura).build());

            String nombres = factura.getCliente().getNombres() + " " + factura.getCliente().getApellidos();
            String usuario = auth != null ? auth.getName() : "sistema";
            String valorStr = String.format("%,.0f", factura.getValor());

            if (suspensionNotify) {
                List<FacturaDto> pendientes = facturaDao.facturasPendientesByCliente(factura.getCliente().getId())
                        .stream().filter(f -> f.getIdFactura() != id).collect(java.util.stream.Collectors.toList());
                StringBuilder msg = new StringBuilder();
                msg.append("\u2705 *Pago Recibido*\n\n");
                msg.append("Estimado(a) ").append(nombres).append(",\n\n");
                msg.append("Hemos recibido el pago de su factura #").append(id)
                   .append(" por valor de $").append(valorStr).append(".\n");
                if (!pendientes.isEmpty()) {
                    double totalDeuda = pendientes.stream().mapToDouble(FacturaDto::getValorFactura).sum();
                    msg.append("\n\u26A0\uFE0F *A\u00fan tiene facturas pendientes:*\n\n");
                    for (FacturaDto f : pendientes) {
                        msg.append("  \u2022 Factura #").append(f.getIdFactura())
                           .append(" - $").append(String.format("%,.0f", f.getValorFactura()));
                        if (f.getMora() > 0) msg.append(" (").append(f.getMora()).append(" d\u00edas)");
                        msg.append("\n");
                    }
                    msg.append("\n\uD83D\uDCB0 *Total pendiente: $").append(String.format("%,.0f", totalDeuda)).append("*\n");
                } else {
                    msg.append("\n\uD83C\uDF89 *No tiene facturas pendientes.* \u00a1Gracias!");
                }
                msg.append(org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO).append("\nAtt. SYSRED");
                whatsappService.sendSimpleMessageWasenderapi(factura.getCliente().getTelefono(), msg.toString());
                whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID,
                        "\u2705 Pago recibido: " + nombres + " | Factura #" + id + " | $" + valorStr
                        + (pendientes.isEmpty() ? " | Sin deuda" : " | Pendientes: " + pendientes.size())
                        + " | Por: " + usuario);
            }

            Map<String, String> result = new java.util.LinkedHashMap<>();
            result.put("status", "ok");
            result.put("cliente", nombres);
            result.put("factura", String.valueOf(id));
            result.put("valor", valorStr);
            result.put("message", "Pago registrado");
            log.info("[PAGAR_FACTURA] Factura #{} | {} | ${} | Por: {}", id, nombres, valorStr, usuario);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return error("PAGAR_FACTURA", "Error al pagar factura " + id, e);
        }
    }

    @PutMapping("/facturas/{id}/recordar")
    public ResponseEntity<Map<String, String>> recordarFactura(@PathVariable int id) {
        try {
            org.wispcrm.modelo.facturas.Factura factura = facturaDao.findById(id).orElse(null);
            if (factura == null) return badRequest("RECORDAR_FACTURA", "Factura " + id + " no encontrada");
            factura.setNotificacion(factura.getNotificacion() + 1);
            facturaDao.save(factura);
            String nombres = factura.getCliente().getNombres() + " " + factura.getCliente().getApellidos();
            whatsappService.sendSimpleMessageWasenderapi(factura.getCliente().getTelefono(),
                    "Estimado(a) " + nombres + ", no hemos recibido el pago de su factura #" + id + " por valor de $" + String.format("%,.0f", factura.getValor()) + "." + org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO + "Att. SYSRED");
            return ok("RECORDAR_FACTURA", "Recordatorio enviado a " + nombres);
        } catch (Exception e) {
            return error("RECORDAR_FACTURA", "Error al enviar recordatorio factura " + id, e);
        }
    }

    // ==================== PAGOS ====================

    @org.springframework.transaction.annotation.Transactional
    @PutMapping("/facturas/batch/pagar")
    public ResponseEntity<Map<String, Object>> pagarBatch(@RequestBody List<Integer> ids, Authentication auth) {
        int ok = 0, fail = 0;
        String usuario = auth != null ? auth.getName() : "sistema";
        for (int id : ids) {
            try {
                org.wispcrm.modelo.facturas.Factura f = facturaDao.findById(id).orElse(null);
                if (f == null || !f.isEstado()) { fail++; continue; }
                f.setEstado(false);
                facturaDao.save(f);
                pagosDao.save(org.wispcrm.modelo.pagos.Pago.builder().pago(f.getValor()).saldo(0).factura(f).build());
                ok++;

                if (suspensionNotify) {
                    String nombres = f.getCliente().getNombres() + " " + f.getCliente().getApellidos();
                    String valorStr = String.format("%,.0f", f.getValor());
                    List<FacturaDto> pendientes = facturaDao.facturasPendientesByCliente(f.getCliente().getId())
                            .stream().filter(p -> p.getIdFactura() != id).collect(java.util.stream.Collectors.toList());
                    StringBuilder msg = new StringBuilder();
                    msg.append("\u2705 *Pago Recibido*\n\n");
                    msg.append("Estimado(a) ").append(nombres).append(",\n\n");
                    msg.append("Hemos recibido el pago de su factura #").append(id)
                       .append(" por valor de $").append(valorStr).append(".\n");
                    if (!pendientes.isEmpty()) {
                        double totalDeuda = pendientes.stream().mapToDouble(FacturaDto::getValorFactura).sum();
                        msg.append("\n\u26A0\uFE0F *A\u00fan tiene facturas pendientes:*\n\n");
                        for (FacturaDto p : pendientes) {
                            msg.append("  \u2022 Factura #").append(p.getIdFactura())
                               .append(" - $").append(String.format("%,.0f", p.getValorFactura()));
                            if (p.getMora() > 0) msg.append(" (").append(p.getMora()).append(" d\u00edas)");
                            msg.append("\n");
                        }
                        msg.append("\n\uD83D\uDCB0 *Total pendiente: $").append(String.format("%,.0f", totalDeuda)).append("*\n");
                    } else {
                        msg.append("\n\uD83C\uDF89 *No tiene facturas pendientes.* \u00a1Gracias!");
                    }
                    msg.append(org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO).append("\nAtt. SYSRED");
                    whatsappService.sendSimpleMessageWasenderapi(f.getCliente().getTelefono(), msg.toString());
                    whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID,
                            "\u2705 Pago recibido: " + nombres + " | Factura #" + id + " | $" + valorStr
                            + (pendientes.isEmpty() ? " | Sin deuda" : " | Pendientes: " + pendientes.size())
                            + " | Por: " + usuario);
                }
            } catch (Exception e) { fail++; log.error("[PAGAR_BATCH] Error factura {}: {}", id, e.getMessage()); }
        }
        log.info("[PAGAR_BATCH] Pagadas: {} | Fallidas: {} | Por: {}", ok, fail, usuario);
        return ResponseEntity.ok(Map.of("status", "ok", "message", ok + " pagos registrados" + (fail > 0 ? ", " + fail + " fallidos" : "")));
    }

    @org.springframework.transaction.annotation.Transactional
    @PutMapping("/facturas/batch/eliminar")
    public ResponseEntity<Map<String, Object>> eliminarBatch(@RequestBody List<Integer> ids) {
        int ok = 0, fail = 0;
        for (int id : ids) {
            try {
                org.wispcrm.modelo.facturas.Factura f = facturaDao.findById(id).orElse(null);
                if (f == null) { fail++; continue; }
                facturaDao.delete(f);
                ok++;
            } catch (Exception e) { fail++; log.error("[ELIMINAR_BATCH] Error factura {}: {}", id, e.getMessage()); }
        }
        log.info("[ELIMINAR_BATCH] Eliminadas: {} | Fallidas: {}", ok, fail);
        return ResponseEntity.ok(Map.of("status", "ok", "message", ok + " facturas eliminadas" + (fail > 0 ? ", " + fail + " fallidas" : "")));
    }

    @PutMapping("/facturas/batch/aviso-suspension")
    public ResponseEntity<Map<String, Object>> avisoBatch(@RequestBody List<Integer> ids) {
        int ok = 0, fail = 0;
        java.time.LocalDate manana = java.time.LocalDate.now().plusDays(1);
        String fechaSuspension = manana.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        for (int id : ids) {
            try {
                org.wispcrm.modelo.facturas.Factura f = facturaDao.findById(id).orElse(null);
                if (f == null) { fail++; continue; }
                String nombres = f.getCliente().getNombres() + " " + f.getCliente().getApellidos();
                int mora = (int) ((System.currentTimeMillis() - f.getFechavencimiento().getTime()) / (1000 * 60 * 60 * 24));
                String msg = String.format(
                    "\u26A0\uFE0F *AVISO DE SUSPENSI\u00d3N*\n\n" +
                    "Estimado(a) %s,\n\n" +
                    "Su servicio de internet se encuentra en mora de *%d d\u00edas*.\n\n" +
                    "Si no realiza el pago antes del *%s*, su servicio ser\u00e1 *autosuspendido*.\n\n" +
                    "Para evitar la suspensi\u00f3n, realice su pago:%s\nAtt. SYSRED",
                    nombres, mora, fechaSuspension, org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO
                );
                whatsappService.sendSimpleMessageWasenderapi(f.getCliente().getTelefono(), msg);
                ok++;
            } catch (Exception e) { fail++; log.error("[AVISO_SUSPENSION] Error factura {}: {}", id, e.getMessage()); }
        }
        log.info("[AVISO_SUSPENSION] Enviados: {} | Fallidos: {}", ok, fail);
        return ResponseEntity.ok(Map.of("status", "ok", "message", ok + " avisos enviados" + (fail > 0 ? ", " + fail + " fallidos" : "")));
    }

    @PutMapping("/facturas/batch/recordar")
    public ResponseEntity<Map<String, Object>> recordarBatch(@RequestBody List<Integer> ids) {
        int ok = 0, fail = 0;
        for (int id : ids) {
            try {
                org.wispcrm.modelo.facturas.Factura f = facturaDao.findById(id).orElse(null);
                if (f == null) { fail++; continue; }
                f.setNotificacion(f.getNotificacion() + 1);
                facturaDao.save(f);
                String nombres = f.getCliente().getNombres() + " " + f.getCliente().getApellidos();
                whatsappService.sendSimpleMessageWasenderapi(f.getCliente().getTelefono(),
                        "Estimado(a) " + nombres + ", no hemos recibido el pago de su factura #" + id + " por valor de $" + String.format("%,.0f", f.getValor()) + "." + org.wispcrm.utils.ConstantMensaje.MEDIOS_DE_PAGO + "Att. SYSRED");
                ok++;
            } catch (Exception e) { fail++; log.error("[RECORDAR_BATCH] Error factura {}: {}", id, e.getMessage()); }
        }
        log.info("[RECORDAR_BATCH] Recordatorios: {} | Fallidos: {}", ok, fail);
        return ResponseEntity.ok(Map.of("status", "ok", "message", ok + " recordatorios enviados" + (fail > 0 ? ", " + fail + " fallidos" : "")));
    }

    @PutMapping("/clientes/batch/suspender")
    public ResponseEntity<Map<String, Object>> suspenderBatch(@RequestBody List<Integer> clienteIds) {
        int ok = 0, fail = 0;
        for (int cid : clienteIds) {
            try {
                ResponseEntity<Map<String, String>> res = suspenderCliente(cid);
                if (res.getStatusCode().is2xxSuccessful()) ok++; else fail++;
            } catch (Exception e) { fail++; log.error("[SUSPENDER_BATCH] Error cliente {}: {}", cid, e.getMessage()); }
        }
        log.info("[SUSPENDER_BATCH] Suspendidos: {} | Fallidos: {}", ok, fail);
        return ResponseEntity.ok(Map.of("status", "ok", "message", ok + " clientes suspendidos" + (fail > 0 ? ", " + fail + " fallidos" : "")));
    }

    @GetMapping("/pagos")
    public ResponseEntity<List<PagoDTO>> listarPagos() {
        return ResponseEntity.ok(pagosDao.listaPagosMesActual());
    }

    @GetMapping("/pagos/recientes")
    public ResponseEntity<List<PagoDTO>> pagosRecientes() {
        return ResponseEntity.ok(pagosDao.findLastTenPagos(PageRequest.of(0, 10)));
    }

    @GetMapping("/pagos/mensual")
    public ResponseEntity<List<PagoMensualDTO>> pagosMensuales() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.MONTH, -11);
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1);
        return ResponseEntity.ok(pagosDao.pagosPorMes(cal.getTime()));
    }

    // ==================== IPs ====================

    @GetMapping("/ips")
    public ResponseEntity<List<DireccionIp>> listarIps() {
        return ResponseEntity.ok(direccionIpDao.findAll());
    }

    @GetMapping("/ips/disponibles")
    public ResponseEntity<List<DireccionIp>> listarIpsDisponibles() {
        return ResponseEntity.ok(direccionIpDao.findByDisponibleTrue());
    }

    @PostMapping("/ips")
    public ResponseEntity<Map<String, String>> crearIp(@RequestBody DireccionIp ip) {
        try {
            ip.setDisponible(true);
            direccionIpDao.save(ip);
            return ok("CREAR_IP", "IP " + ip.getIp() + " registrada");
        } catch (Exception e) {
            return error("CREAR_IP", "Error al registrar IP", e);
        }
    }

    @DeleteMapping("/ips/{id}")
    public ResponseEntity<Map<String, String>> eliminarIp(@PathVariable int id) {
        try {
            direccionIpDao.deleteById(id);
            return ok("ELIMINAR_IP", "IP eliminada");
        } catch (Exception e) {
            return error("ELIMINAR_IP", "Error al eliminar IP", e);
        }
    }

    // ==================== PLANES & PROFILES ====================

    @GetMapping("/planes")
    public ResponseEntity<List<Plan>> listarPlanes() {
        return ResponseEntity.ok(planService.findAll());
    }

    @PostMapping("/planes")
    public ResponseEntity<Map<String, String>> savePlan(@RequestBody Plan plan) {
        try {
            planService.save(plan);
            return ok("GUARDAR_PLAN", "Plan " + plan.getNombre() + " guardado");
        } catch (Exception e) {
            return error("GUARDAR_PLAN", "Error al guardar plan", e);
        }
    }

    @GetMapping("/mikrotik/profiles")
    public ResponseEntity<?> mikrotikProfiles() {
        try {
            return ResponseEntity.ok(Map.of(
                "mikrotikProfiles", funciones.listPPPoEProfiles(),
                "dbProfiles", profileService.findAll()
            ));
        } catch (Exception e) {
            return error("MIKROTIK_PROFILES", "Error consultando profiles de MikroTik", e);
        }
    }

    @GetMapping("/profiles")
    public ResponseEntity<List<Profile>> listarProfiles() {
        return ResponseEntity.ok(profileService.findAll());
    }

    // ==================== ÓRDENES ====================

    @GetMapping("/ordenes")
    public ResponseEntity<List<Map<String, Object>>> listarOrdenes() {
        return ResponseEntity.ok(ordenService.findAll().stream().map(this::ordenToMap).collect(java.util.stream.Collectors.toList()));
    }

    @GetMapping("/ordenes/tipos")
    public ResponseEntity<List<TipoOrden>> listarTipos() {
        return ResponseEntity.ok(ordenService.findAllTipoOrden());
    }

    @GetMapping("/ordenes/operarios")
    public ResponseEntity<List<Operario>> listarOperarios() {
        return ResponseEntity.ok(ordenService.findAllOperario());
    }

    @PostMapping("/ordenes")
    public ResponseEntity<Map<String, String>> crearOrden(@RequestBody Map<String, Object> body) {
        try {
            Orden orden = new Orden();
            orden.setDescripcion((String) body.get("descripcion"));
            orden.setFechaInicio(new java.util.Date());
            orden.setEstado(EstadoOrden.ABIERTA);

            int clienteId = Integer.parseInt(body.get("clienteId").toString());
            orden.setCliente(clienteService.findById(clienteId));

            Object tipoId = body.get("tipoOrdenId");
            if (tipoId != null && !tipoId.toString().isBlank())
                orden.setTipoOrden(ordenService.findAllTipoOrden().stream()
                    .filter(t -> t.getId() == Integer.parseInt(tipoId.toString())).findFirst().orElse(null));

            Object opId = body.get("operarioId");
            if (opId != null && !opId.toString().isBlank())
                orden.setOperario(ordenService.findAllOperario().stream()
                    .filter(o -> o.getId() == Integer.parseInt(opId.toString())).findFirst().orElse(null));

            Orden saved = ordenService.createOrden(orden);

            String msg = String.format(
                "\uD83D\uDD27 *Nueva Orden #%d*\n" +
                "\uD83D\uDC64 *Cliente:* %s\n" +
                "\uD83D\uDCCB *Tipo:* %s\n" +
                "\uD83D\uDCDD *Descripci\u00f3n:* %s\n" +
                "\uD83D\uDC77 *T\u00e9cnico:* %s",
                saved.getId(),
                saved.getCliente().getNombres() + " " + saved.getCliente().getApellidos(),
                saved.getTipoOrden() != null ? saved.getTipoOrden().getDescripcion() : "N/A",
                saved.getDescripcion(),
                saved.getOperario() != null ? saved.getOperario().getNombres() : "N/A"
            );
            whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID, msg);

            return ok("CREAR_ORDEN", "Orden #" + saved.getId() + " creada y notificada al grupo");
        } catch (Exception e) {
            return error("CREAR_ORDEN", "Error al crear orden", e);
        }
    }

    @PostMapping("/ordenes/{id}/cerrar")
    public ResponseEntity<Map<String, String>> cerrarOrden(@PathVariable int id, @RequestBody Map<String, String> body) {
        try {
            String comentario = body.get("comentario");
            Orden orden = ordenService.cerrarOrden(id, comentario);

            String msg = String.format(
                "\u2705 *Orden #%d CERRADA*\n" +
                "\uD83D\uDC64 *Cliente:* %s\n" +
                "\uD83D\uDCCB *Tipo:* %s\n" +
                "\uD83D\uDD27 *Trabajo realizado:* %s\n" +
                "\uD83D\uDC77 *T\u00e9cnico:* %s",
                orden.getId(),
                orden.getCliente().getNombres() + " " + orden.getCliente().getApellidos(),
                orden.getTipoOrden() != null ? orden.getTipoOrden().getDescripcion() : "N/A",
                comentario,
                orden.getOperario() != null ? orden.getOperario().getNombres() : "N/A"
            );
            whatsappService.sendSimpleMessageToGroupWasApiSender(WHATSAPP_GROUP_ID, msg);

            return ok("CERRAR_ORDEN", "Orden #" + id + " cerrada y notificada al grupo");
        } catch (Exception e) {
            return error("CERRAR_ORDEN", "Error al cerrar orden", e);
        }
    }

    @PostMapping("/ordenes/cerrar-todas")
    public ResponseEntity<Map<String, String>> cerrarTodasOrdenes() {
        try {
            List<Orden> cerradas = ordenService.cerrarTodasAbiertas();
            return ok("CERRAR_TODAS", cerradas.size() + " órdenes cerradas");
        } catch (Exception e) {
            return error("CERRAR_TODAS", "Error al cerrar órdenes", e);
        }
    }

    private Map<String, Object> ordenToMap(Orden o) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", o.getId());
        m.put("clienteNombre", o.getCliente() != null ? o.getCliente().getNombres() + " " + o.getCliente().getApellidos() : "");
        m.put("tipoOrden", o.getTipoOrden() != null ? o.getTipoOrden().getDescripcion() : "");
        m.put("descripcion", o.getDescripcion());
        m.put("operario", o.getOperario() != null ? o.getOperario().getNombres() : "");
        m.put("fechaInicio", o.getFechaInicio() != null ? new java.text.SimpleDateFormat("dd/MM/yyyy").format(o.getFechaInicio()) : "");
        m.put("estado", o.getEstado() != null ? o.getEstado().name() : "ABIERTA");
        m.put("comentarioCierre", o.getComentarioCierre());
        return m;
    }
}
