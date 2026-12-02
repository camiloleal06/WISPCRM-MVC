const FacturasPage = {
    async render() {
        const facturas = await API.get('/facturas');
        if (!facturas) return '';
        const rows = facturas.map(f => {
            const moraBadge = f.mora > 15
                ? `<span class="badge bg-danger">${f.mora} días</span>`
                : f.mora > 7
                    ? `<span class="badge bg-warning">${f.mora} días</span>`
                    : `<span class="badge bg-success">${f.mora} días</span>`;
            const suspenderBtn = f.mora > 7 && Utils.isAdmin()
                ? `<button class="btn btn-dark btn-sm" onclick="FacturasPage.suspender(${f.clienteId})" title="Suspender"><i class="fas fa-ban"></i></button>`
                : '';
            return `
            <tr>
                <td><input type="checkbox" class="fac-check" data-id="${f.idFactura}" data-cliente="${f.clienteId}"></td>
                <td>${f.idFactura}</td>
                <td>${f.nombres}</td>
                <td>${f.telefonoCliente}</td>
                <td>${Utils.formatMoney(f.valorFactura)}</td>
                <td>${f.diapago}</td>
                <td>${moraBadge}</td>
                <td class="text-nowrap">
                    <button class="btn btn-primary btn-sm" onclick="FacturasPage.pagar(${f.idFactura}, '${(f.nombres || '').replace(/'/g, '&#39;')}')"><i class="fas fa-money-bill"></i></button>
                    ${!Utils.isCajero() ? `<a href="/descargarfactura/${f.idFactura}" class="btn btn-success btn-sm" target="_blank"><i class="fas fa-download"></i></a>` : ''}
                    ${!Utils.isCajero() ? `<button class="btn btn-info btn-sm" onclick="FacturasPage.recordar(${f.idFactura})"><i class="fas fa-bell"></i></button>` : ''}
                    ${suspenderBtn}
                    ${Utils.isAdmin() ? `<button class="btn btn-danger btn-sm" onclick="FacturasPage.eliminar(${f.idFactura})"><i class="fas fa-trash"></i></button>` : ''}
                </td>
            </tr>`;
        }).join('');

        return `
        <div class="content-header"><div class="container-fluid">
            <div class="row">
                <div class="col-sm-4"><h1 class="m-0">Facturas Pendientes</h1></div>
                <div class="col-sm-8 text-right" id="batch-bar" style="display:none;">
                    <span id="batch-count" class="badge bg-primary mr-2">0 seleccionadas</span>
                    <button class="btn btn-primary btn-sm" onclick="FacturasPage.batchPagar()"><i class="fas fa-money-bill mr-1"></i>Pagar</button>
                    <button class="btn btn-info btn-sm" onclick="FacturasPage.batchRecordar()"><i class="fas fa-bell mr-1"></i>Recordar</button>
                    ${Utils.isAdmin() ? '<button class="btn btn-dark btn-sm" onclick="FacturasPage.batchSuspender()"><i class="fas fa-ban mr-1"></i>Suspender</button>' : ''}
                    ${Utils.isAdmin() ? '<button class="btn btn-warning btn-sm" onclick="FacturasPage.batchAvisoSuspension()"><i class="fas fa-exclamation-triangle mr-1"></i>Aviso Suspensión</button>' : ''}
                    ${Utils.isAdmin() ? '<button class="btn btn-danger btn-sm" onclick="FacturasPage.batchEliminar()"><i class="fas fa-trash mr-1"></i>Eliminar</button>' : ''}
                    <button class="btn btn-secondary btn-sm" onclick="FacturasPage.clearSelection()"><i class="fas fa-times"></i></button>
                </div>
            </div>
        </div></div>
        <section class="content"><div class="container-fluid">
            <div class="card">
                <div class="card-body">
                    <table id="tbl-facturas" class="table table-bordered table-striped">
                        <thead><tr>
                            <th><input type="checkbox" id="select-all"></th>
                            <th>ID</th><th>Cliente</th><th>Teléfono</th><th>Valor</th><th>Día Pago</th><th>Mora</th><th>Acciones</th>
                        </tr></thead>
                        <tbody>${rows}</tbody>
                    </table>
                </div>
            </div>
        </div></section>`;
    },

    afterRender() {
        var table = Utils.initDataTable('#tbl-facturas');
        $('#tbl-facturas').on('change', '#select-all', function() {
            var checked = this.checked;
            $('#tbl-facturas tbody .fac-check').prop('checked', checked);
            FacturasPage.updateBatchBar();
        });
        $('#tbl-facturas tbody').on('change', '.fac-check', function() {
            FacturasPage.updateBatchBar();
        });
    },

    getSelectedIds() {
        var ids = [];
        $('#tbl-facturas tbody .fac-check:checked').each(function() { ids.push(parseInt($(this).data('id'))); });
        return ids;
    },

    getSelectedData() {
        var items = [];
        $('#tbl-facturas tbody .fac-check:checked').each(function() {
            var row = $(this).closest('tr');
            items.push({
                id: parseInt($(this).data('id')),
                clienteId: parseInt($(this).data('cliente')),
                nombre: row.find('td').eq(2).text().trim(),
                valor: row.find('td').eq(4).text().trim()
            });
        });
        return items;
    },

    getSelectedClienteIds() {
        var set = new Set();
        $('#tbl-facturas tbody .fac-check:checked').each(function() { set.add(parseInt($(this).data('cliente'))); });
        return [...set];
    },

    updateBatchBar() {
        var count = $('#tbl-facturas tbody .fac-check:checked').length;
        var bar = document.getElementById('batch-bar');
        var badge = document.getElementById('batch-count');
        bar.style.display = count > 0 ? '' : 'none';
        badge.textContent = count + ' seleccionada' + (count !== 1 ? 's' : '');
    },

    clearSelection() {
        $('#tbl-facturas tbody .fac-check').prop('checked', false);
        $('#select-all').prop('checked', false);
        this.updateBatchBar();
    },

    // ========== ACCIONES INDIVIDUALES ==========

    async pagar(id, nombre) {
        const confirm = await Swal.fire({
            title: '¿Registrar pago?',
            html: `<p style="font-size:1.5em;font-weight:bold;margin:12px 0">${nombre}</p><p>¿Estás seguro de registrar este pago?</p>`,
            icon: 'question',
            showCancelButton: true,
            confirmButtonColor: '#28a745',
            confirmButtonText: 'Sí, pagar',
            cancelButtonText: 'Cancelar'
        });
        if (!confirm.isConfirmed) return;
        Utils.showLoading('Registrando pago...');
        const res = await API.put('/facturas/' + id + '/pagar');
        Utils.hideLoading();
        if (res) { Utils.notify(`✅ ${res.cliente} | Factura #${res.factura} | $${res.valor}`); Router.navigate('#/facturas'); }
    },

    async eliminar(id) {
        const res = await Utils.confirmAndRun('¿Eliminar factura?', 'Esta acción no se puede deshacer.', 'Eliminando...',
            () => API.delete('/facturas/' + id));
        if (res) { Utils.notify('Factura eliminada'); Router.navigate('#/facturas'); }
    },

    async recordar(id) {
        const res = await Utils.confirmAndRun('¿Enviar recordatorio?', 'Se enviará un mensaje por WhatsApp.', 'Enviando...',
            () => API.put('/facturas/' + id + '/recordar'));
        if (res) { Utils.notify(res.message || 'Recordatorio enviado'); Router.navigate('#/facturas'); }
    },

    async suspender(clienteId) {
        const res = await Utils.confirmAndRun('⚠️ ¿Suspender servicio?', 'Se bloqueará el internet y se notificará por WhatsApp.', 'Suspendiendo...',
            () => API.put('/clientes/' + clienteId + '/suspender'));
        if (res) {
            if (res.status === 'ok') Utils.notify(res.message);
            else Utils.notify(res?.message || 'Error', 'error');
            Router.navigate('#/facturas');
        }
    },

    // ========== ACCIONES EN LOTE ==========

    async batchPagar() {
        const data = this.getSelectedData();
        const ids = data.map(d => d.id);

        // Agrupar por cliente
        const porCliente = {};
        data.forEach(d => {
            if (!porCliente[d.clienteId]) porCliente[d.clienteId] = { nombre: d.nombre, facturas: [] };
            porCliente[d.clienteId].facturas.push({ id: d.id, valor: d.valor });
        });

        const clientes = Object.values(porCliente);
        const mismoCliente = clientes.length === 1;

        let html = mismoCliente
            ? `<p style="font-size:1.4em;font-weight:bold;margin:8px 0">${clientes[0].nombre}</p>`
            : `<p><strong>${clientes.length} clientes seleccionados</strong></p>`;

        html += '<table class="table table-sm table-bordered mt-2" style="font-size:0.9em">';
        html += '<thead><tr><th>#Factura</th><th>Cliente</th><th>Valor</th></tr></thead><tbody>';
        data.forEach(d => {
            html += `<tr><td>#${d.id}</td><td>${mismoCliente ? '—' : d.nombre}</td><td>${d.valor}</td></tr>`;
        });
        html += '</tbody></table>';
        html += `<p class="mt-2">¿Estás seguro de registrar ${ids.length} pago${ids.length > 1 ? 's' : ''}?</p>`;

        const confirm = await Swal.fire({
            title: '💰 ¿Registrar pagos?',
            html,
            icon: 'question',
            showCancelButton: true,
            confirmButtonColor: '#28a745',
            confirmButtonText: 'Sí, pagar',
            cancelButtonText: 'Cancelar'
        });
        if (!confirm.isConfirmed) return;
        Utils.showLoading(`Pagando ${ids.length} facturas...`);
        const res = await API.put('/facturas/batch/pagar', ids);
        Utils.hideLoading();
        if (res) { Utils.notify(`✅ ${res.message}`); Router.navigate('#/facturas'); }
    },

    async batchEliminar() {
        const ids = this.getSelectedIds();
        const res = await Utils.confirmAndRun(`¿Eliminar ${ids.length} facturas?`, 'Esta acción no se puede deshacer.', `Eliminando ${ids.length} facturas...`,
            () => API.put('/facturas/batch/eliminar', ids));
        if (res) { Utils.notify(res.message); Router.navigate('#/facturas'); }
    },

    async batchRecordar() {
        const ids = this.getSelectedIds();
        const res = await Utils.confirmAndRun(`¿Enviar ${ids.length} recordatorios?`, 'Se enviará WhatsApp a cada cliente.', `Enviando ${ids.length} recordatorios...`,
            () => API.put('/facturas/batch/recordar', ids));
        if (res) { Utils.notify(res.message); Router.navigate('#/facturas'); }
    },

    async batchAvisoSuspension() {
        const ids = this.getSelectedIds();
        const res = await Utils.confirmAndRun(`⚠️ ¿Enviar aviso de suspensión a ${ids.length} clientes?`, 'Se notificará por WhatsApp que su servicio será suspendido mañana.', `Enviando ${ids.length} avisos...`,
            () => API.put('/facturas/batch/aviso-suspension', ids));
        if (res) { Utils.notify(res.message); Router.navigate('#/facturas'); }
    },

    async batchSuspender() {
        const ids = this.getSelectedClienteIds();
        const res = await Utils.confirmAndRun(`⚠️ ¿Suspender ${ids.length} clientes?`, 'Se bloqueará el internet de cada cliente.', `Suspendiendo ${ids.length} clientes...`,
            () => API.put('/clientes/batch/suspender', ids));
        if (res) { Utils.notify(res.message); Router.navigate('#/facturas'); }
    },

    async facturarEnLote() {
        const confirm = await Utils.confirm('¿Facturar en lote?', 'Se generarán facturas para los clientes del rango de días correspondiente al día de hoy.');
        if (!confirm.isConfirmed) return;
        Utils.showLoading('Generando facturas...');
        const res = await API.post('/facturas/lote');
        Utils.hideLoading();
        if (!res) return;
        Swal.fire({
            title: '✅ Facturación Completada',
            html: `
                <div class="text-left">
                    <p><strong>Período:</strong> ${res.periodo}</p>
                    <p><strong>Rango:</strong> ${res.rangoDias}</p>
                    <hr>
                    <p><span class="badge badge-success" style="font-size:1.1em">✅ Generadas: ${res.generadas}</span></p>
                    <p><span class="badge badge-secondary" style="font-size:1.1em">⏭ Omitidas: ${res.omitidas}</span></p>
                    <p><span class="badge badge-info" style="font-size:1.1em">📋 Total clientes: ${res.total}</span></p>
                    <small class="text-muted">Los WhatsApp se están enviando en segundo plano.</small>
                </div>`,
            icon: 'success',
            confirmButtonText: 'Ver Facturas',
        }).then(() => Router.navigate('#/facturas'));
    }
};
