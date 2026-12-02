package org.wispcrm.utils;

public final class AppConstants {

    private AppConstants() {}

    // ==================== EMPRESA ====================
    public static final String EMPRESA = "SYSRED";
    public static final String ATT = "\nAtt. " + EMPRESA;
    public static final String WHATSAPP_GROUP_ID = "120363146011086828@g.us";

    // ==================== FORMATO ====================
    public static final String FMT_MONEDA = "%,.0f";

    // ==================== URLS ====================
    public static final String RUTA_DESCARGA_FACTURA_DOCS = "http://sysredcartagena.duckdns.org/facturas/";
    public static final String RUTA_DESCARGA_ORDEN_DE_SERVICIO = "http://sysredcartagena.duckdns.org:8889/descargarorden/";

    // ==================== ACCIONES ====================
    public static final String ACTION_CREAR_CLIENTE = "CREAR_CLIENTE";
    public static final String ACTION_EDITAR_CLIENTE = "EDITAR_CLIENTE";
    public static final String ACTION_DESACTIVAR_CLIENTE = "DESACTIVAR_CLIENTE";
    public static final String ACTION_REACTIVAR_CLIENTE = "REACTIVAR_CLIENTE";
    public static final String ACTION_REACTIVAR_FORZADO = "REACTIVAR_FORZADO";
    public static final String ACTION_SUSPENDER_CLIENTE = "SUSPENDER_CLIENTE";
    public static final String ACTION_PAGAR_FACTURA = "PAGAR_FACTURA";
    public static final String ACTION_RECORDAR_FACTURA = "RECORDAR_FACTURA";
    public static final String ACTION_ELIMINAR_FACTURA = "ELIMINAR_FACTURA";
    public static final String ACTION_GUARDAR_PLAN = "GUARDAR_PLAN";
    public static final String ACTION_FACTURAR_LOTE = "FACTURAR_LOTE";

    // ==================== NÚMEROS ====================
    public static final int ZERO_INT = 0;
    public static final int DASHBOARD_TOP_LIMIT = 10;
    public static final int DASHBOARD_ULTIMOS_PAGOS_LIMIT = 5;
    public static final int DASHBOARD_DIAS_POR_VENCER = 7;
    public static final int PAGOS_RECIENTES_LIMIT = 10;
    public static final int MESES_HISTORICO_PAGOS = -11;
    public static final int FACTURACION_RANGO1_INICIO = 1;
    public static final int FACTURACION_RANGO1_FIN = 10;
    public static final int FACTURACION_RANGO2_INICIO = 11;
    public static final int FACTURACION_RANGO2_FIN = 20;
    public static final int FACTURACION_RANGO3_INICIO = 21;
    public static final int FACTURACION_RANGO3_FIN = 31;
    public static final int MIKROTIK_TIMEOUT_MS = 10000;

    // ==================== REPORTES ====================
    public static final String PARAM_FACTURA_ID = "factura_id";
    public static final String PARAM_ORDER_ID = "orden_id";
    public static final String ERROR_GENERANDO_REPORTE = "Error generando reporte";

    // ==================== MEDIOS DE PAGO ====================
    public static final String MEDIOS_DE_PAGO = "\n\uD83D\uDCB3 *Medios de pago:*\n"
            + "  \u2022 Nequi: 3225996394\n"
            + "  \u2022 Bancolombia: 91210673038\n"
            + "  \u2022 Llave BReB: @BBCPA639\n";

    // ==================== PLANTILLAS WHATSAPP ====================
    public static final String TPL_REACTIVACION =
            "\u2705 *Servicio Reactivado*\n\n"
            + "Estimado(a) %s,\n\n"
            + "Su servicio de internet ha sido *reactivado*.\n\n"
            + "Gracias por su pago." + ATT;

    public static final String TPL_REACTIVACION_GRUPO =
            "\u2705 *Servicio reactivado:* %s | IP: %s";

    public static final String TPL_SUSPENSION =
            "\u26A0\uFE0F *AVISO DE SUSPENSI\u00d3N*\n\n"
            + "Estimado(a) %s,\n\n"
            + "Su servicio de internet ha sido *suspendido* por las siguientes facturas pendientes:\n\n"
            + "%s"
            + "\uD83D\uDCB0 *Total adeudado: %s*\n\n"
            + "Para reactivar su servicio, realice el pago y comun\u00edquese con nosotros."
            + MEDIOS_DE_PAGO + ATT;

    public static final String TPL_SUSPENSION_GRUPO =
            "\uD83D\uDEAB *Servicio suspendido:* %s | Deuda: %s | IP: %s";

    public static final String TPL_AVISO_COBRO =
            "\u26A0\uFE0F *AVISO DE COBRO*\n\n"
            + "Estimado(a) %s,\n\n"
            + "Le recordamos que tiene las siguientes facturas pendientes:\n\n"
            + "%s"
            + "\uD83D\uDCB0 *Total adeudado: %s*\n\n"
            + "Si no realiza el pago, su servicio ser\u00e1 *suspendido*."
            + MEDIOS_DE_PAGO + ATT;

    public static final String TPL_AVISO_COBRO_GRUPO =
            "\u26A0\uFE0F Aviso de cobro enviado a: %s | Deuda: %s | MikroTik NO disponible";

    public static final String TPL_PAGO_RECIBIDO_GRUPO =
            "\u2705 Pago recibido: %s | Factura #%d | $%s%s";

    public static final String TPL_RECORDATORIO =
            "Estimado(a) %s, no hemos recibido el pago de su factura #%d por valor de $%s."
            + MEDIOS_DE_PAGO + ATT;

    // ==================== EMAIL ====================
    public static final String EMAIL_ASUNTO_FACTURA = "Llegó tu factura %s";

    // ==================== RESPUESTAS API ====================
    public static final String STATUS_OK = "ok";
    public static final String STATUS_ERROR = "error";
    public static final String KEY_STATUS = "status";
    public static final String KEY_MESSAGE = "message";
    public static final String KEY_ANONYMOUS = "anonymous";
    public static final String FACTURA_NO_ENCONTRADA = " no encontrada";

    // ==================== DASHBOARD KEYS ====================
    public static final String KEY_CLIENTES_ACTIVOS = "clientesActivos";
    public static final String KEY_CLIENTES_INACTIVOS = "clientesInactivos";
    public static final String KEY_CLIENTES_SUSPENDIDOS = "clientesSuspendidos";
    public static final String KEY_PENDIENTES_MES = "pendientesMes";
    public static final String KEY_CANTIDAD_PENDIENTES_MES = "cantidadPendientesMes";
    public static final String KEY_RECAUDADO_MES = "recaudadoMes";
    public static final String KEY_ULTIMOS_PAGOS = "ultimosPagos";
    public static final String KEY_TOP_MOROSOS = "topMorosos";
    public static final String KEY_TOP_DEUDORES = "topDeudores";
    public static final String KEY_CLIENTES_NUEVOS_MES = "clientesNuevosMes";
    public static final String KEY_INGRESO_ESPERADO = "ingresoEsperado";
    public static final String KEY_CLIENTES_CON_DEUDA = "clientesConDeuda";
    public static final String KEY_POR_VENCER = "porVencer";
    public static final String KEY_GENERADAS = "generadas";
    public static final String KEY_OMITIDAS = "omitidas";
    public static final String KEY_TOTAL = "total";

    // ==================== BATCH ACTIONS ====================
    public static final String ACTION_PAGAR_BATCH = "PAGAR_BATCH";
    public static final String ACTION_ELIMINAR_BATCH = "ELIMINAR_BATCH";
    public static final String ACTION_RECORDAR_BATCH = "RECORDAR_BATCH";
    public static final String ACTION_SUSPENDER_BATCH = "SUSPENDER_BATCH";

    // ==================== MORA ====================
    public static final int MORA_DIAS_MINIMO = 5;
    public static final int MORA_DIAS_MAXIMO = 30;
    public static final String CRON_NOTIFICACIONES_MORA = "0 0 9 * * 2,6";
    public static final String TPL_AVISO_MORA =
            "Estimado(a) %s:%n"
            + "Su factura #%s tiene una mora de %d días.%n"
            + "Por favor hacer el pago correspondiente. "
            + "Si ya realizó el pago, comuníquese con nosotros o haga caso omiso.%n"
            + "Gracias por su preferencia.";

    // ==================== SEGURIDAD ====================
    public static final String APPLICATION_JSON = "application/json";
    public static final String SECURITY_UNAUTHORIZED_JSON = "{\"status\":\"error\",\"message\":\"Sesion expirada\"}";
    public static final String SECURITY_API_PREFIX = "/api/";
    public static final String SECURITY_LOGIN_URL = "/login";
    public static final String SECURITY_LOGIN_ERROR_URL = "/login?error=true";
    public static final String SECURITY_LOGOUT_URL = "/login?logout=true";
}
