/**
 * PayOS 6.0 - Comportamiento de la página.
 *
 * Esta parte NO decide nada sobre el dinero: envía lo que el usuario presiona y dibuja lo que
 * responde el servidor Java. Los saldos, las aprobaciones y las comisiones se calculan allá.
 *
 * Ciclo de cada acción:   botón  →  enviar()  →  actualizar()  →  dibujar()
 */
"use strict";

/** Atajo para obtener un elemento de la página por su id. */
const $ = (id) => document.getElementById(id);

// ---------------------------------------------------------------- Estado de la pantalla

let estado = null;          // Última foto del sistema recibida del servidor
let medio = "CHIP";         // Medio de pago elegido
let paso = "MONTO";         // Qué se está cargando: "MONTO" o "PIN"
let monto = "0";
let pin = "";
let ocupado = false;        // Evita un doble cobro si se presiona ENTRAR dos veces
let temporizadorAviso;
let ultimoTicket = null;    // Último comprobante impreso, para no reimprimirlo en cada actualización

// ---------------------------------------------------------------- Comunicación con el servidor

/** Envía una orden y devuelve la respuesta. Al terminar, refresca toda la pantalla. */
async function enviar(ruta, datos = {}) {
  if (ocupado) return null;
  ocupado = true;
  bloquearBotones(true);
  let resultado;
  try {
    const respuesta = await fetch("/api/" + ruta, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(datos),
    });
    resultado = await respuesta.json();
    await actualizar();
  } catch (error) {
    console.error(error);
    resultado = { exito: false, mensaje: "SERVIDOR DETENIDO" };
  } finally {
    ocupado = false;
    bloquearBotones(false);
  }
  $("aviso").textContent = resultado.mensaje;
  return resultado;
}

async function actualizar() {
  const respuesta = await fetch("/api/estado");
  estado = await respuesta.json();
  dibujar();
  if (pestanaBaseVisible()) await cargarBaseDatos();
}

function bloquearBotones(bloquear) {
  document.querySelectorAll("button").forEach((b) => { b.disabled = bloquear; });
}

// ---------------------------------------------------------------- Teclado del POS

const guaranies = (n) => "Gs. " + formatear(n);
/** Agrega el punto de miles: 1250000 → 1.250.000 */
const formatear = (n) => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ".");

const tarjetaElegida = () => estado.tarjetas.find((t) => t.id === $("tarjeta").value);

function presionarDigito(digito) {
  if (paso === "PIN") {
    if (pin.length < 6) pin += digito;
  } else if (monto.length < 8) {
    monto = monto === "0" ? digito : monto + digito;
  }
  dibujarVisor();
}

function corregir() {
  if (paso === "PIN") pin = pin.slice(0, -1);
  else monto = monto.slice(0, -1) || "0";
  dibujarVisor();
}

function volverAlInicio() {
  paso = "MONTO";
  monto = "0";
  pin = "";
  $("cuotas").value = "1";
  dibujarVisor();
}

async function cancelar() {
  if (estado.terminal.qr) await enviar("qr/cancelar");
  volverAlInicio();
  $("aviso").textContent = "CANCELADO";
}

/** La tecla verde: según el paso, pide el PIN, muestra el QR o cobra. */
async function entrar() {
  const importe = Number(monto);
  if (importe === 0) {
    $("aviso").textContent = "INGRESE UN IMPORTE";
    return;
  }
  if (medio === "QR") {
    const r = await enviar("qr/generar", { monto: importe });
    if (r?.exito) volverAlInicio();
    return;
  }
  // El chip y la banda siempre piden PIN; sin contacto, solo si supera el límite.
  const pidePin = medio !== "SIN_CONTACTO" || importe > estado.terminal.limiteSinPin;
  if (pidePin && paso === "MONTO") {
    paso = "PIN";
    $("aviso").textContent = "CLIENTE: INGRESE SU PIN";
    dibujarVisor();
    return;
  }
  if (pidePin && pin.length < 4) {
    $("aviso").textContent = "EL PIN TIENE AL MENOS 4 DÍGITOS";
    return;
  }
  const venta = {
    tarjeta: $("tarjeta").value,
    medio,
    monto: importe,
    pin: pidePin ? pin : null,
    cuotas: tarjetaElegida().tipo === "CREDITO" ? Number($("cuotas").value) : 1,
  };
  volverAlInicio(); // Borra el PIN de la memoria de la página apenas se usa.
  $("aviso").textContent = "PROCESANDO...";
  avisarCliente(await enviar("venta", venta), importe);
}

async function pagarQr() {
  const { id, monto: importe } = estado.terminal.qr;
  $("aviso").textContent = "PROCESANDO QR...";
  avisarCliente(await enviar("qr/pagar", { qr: id, tarjeta: $("tarjeta").value }), importe);
}

/** Muestra en el teléfono el aviso del banco, durante unos segundos. */
function avisarCliente(resultado, importe) {
  if (!resultado) return;
  $("textoNotificacion").textContent = resultado.exito
    ? `Compra aprobada por ${guaranies(importe)}`
    : `Compra no realizada: ${resultado.mensaje}`;
  $("notificacion").classList.remove("hidden");
  clearTimeout(temporizadorAviso);
  temporizadorAviso = setTimeout(() => $("notificacion").classList.add("hidden"), 5000);
}

// ---------------------------------------------------------------- Dibujo de la pantalla

/**
 * Crea un elemento HTML. Usa textContent, que trata todo como texto común: así, ningún dato
 * puede introducir código en la página.
 */
function crear(etiqueta, texto = "", clase = "") {
  const elemento = document.createElement(etiqueta);
  elemento.textContent = texto;
  elemento.className = clase;
  return elemento;
}

function dibujar() {
  const t = estado.terminal;
  $("comercio").textContent = t.comercio;
  $("lote").textContent = "LOTE " + String(t.lote).padStart(6, "0");
  // Abajo en la pantalla: primero lo urgente (reversas), después si la red está fallando.
  const red = estado.escenarios.find((e) => e.id === estado.escenario);
  $("pendientes").textContent = t.reversasPendientes
    ? `REVERSAS PENDIENTES: ${t.reversasPendientes}`
    : estado.escenario !== "NORMAL" ? `⚠ RED: ${red.nombre.toUpperCase()}` : t.id;
  // El ticket se imprime solo cuando hay uno nuevo: así no reaparece el que ya se arrancó.
  if (t.comprobante !== ultimoTicket) {
    ultimoTicket = t.comprobante;
    $("comprobante").textContent = t.comprobante || "     TERMINAL DE COBRO LISTA";
  }
  $("totales").textContent =
    `Lote ${t.lote}: ventas ${guaranies(t.ventas)}, anulaciones ${guaranies(t.anulaciones)}, neto ${guaranies(t.neto)}`;

  dibujarListas();
  dibujarTelefono();
  dibujarVisor();
  dibujarOperaciones();
  dibujarMensajes();
  dibujarLiquidaciones();
}

function dibujarVisor() {
  const enPin = paso === "PIN";
  $("tituloPantalla").textContent = enPin ? `PIN PARA PAGAR ${guaranies(monto)}` : "IMPORTE A COBRAR";
  $("simboloMoneda").textContent = enPin ? "" : "Gs.";
  $("visor").textContent = enPin ? "*".repeat(pin.length) || "_" : formatear(monto);
}

/** Llena las listas desplegables una sola vez, para no perder lo que el usuario eligió. */
function dibujarListas() {
  if ($("tarjeta").options.length === 0) {
    estado.tarjetas.forEach((t) => $("tarjeta").add(new Option(`${t.etiqueta} - ${t.banco}`, t.id)));
    estado.escenarios.forEach((e) => $("escenario").add(new Option(e.nombre, e.id)));
  }
  $("escenario").value = estado.escenario;
  const red = estado.escenarios.find((e) => e.id === estado.escenario);
  $("explicacionEscenario").textContent = red.explicacion;
  $("comoProbarEscenario").textContent = "Para verlo: " + red.comoProbar;
  $("comoProbarEscenario").classList.toggle("alerta", estado.escenario !== "NORMAL");
}

function dibujarTelefono() {
  const t = tarjetaElegida();
  $("titular").textContent = t.titular;
  $("banco").textContent = t.banco;
  $("marca").textContent = t.marca;
  $("tituloSaldo").textContent = t.tipo === "CREDITO" ? "Línea disponible" : "Saldo disponible";
  $("disponible").textContent = guaranies(t.disponible);
  $("retenido").textContent = guaranies(t.retenido);
  $("numeroTarjeta").textContent = t.numero;
  $("filaCuotas").classList.toggle("hidden", t.tipo !== "CREDITO" || medio === "QR");

  const qr = estado.terminal.qr;
  $("sinQr").classList.toggle("hidden", Boolean(qr));
  $("conQr").classList.toggle("hidden", !qr);
  $("btnPagarQr").classList.toggle("hidden", !qr);
  $("montoQr").textContent = qr ? guaranies(qr.monto) : "";
  $("contenidoQr").textContent = qr ? qr.contenido : "";
}

function crearTabla(titulos) {
  const tabla = crear("table");
  const fila = tabla.insertRow();
  titulos.forEach((titulo) => fila.append(crear("th", titulo)));
  return tabla;
}

/** Compara lo que sabe el POS con lo que sabe el procesador: a veces no coinciden, y se nota aquí. */
function dibujarOperaciones() {
  if (estado.operaciones.length === 0) {
    $("operaciones").replaceChildren(crear("p", "Todavía no hay operaciones."));
    return;
  }
  const tabla = crearTabla(["Operación", "Importe", "Estado en el POS", "Estado en la procesadora", ""]);
  [...estado.operaciones].reverse().forEach((op) => {
    const fila = tabla.insertRow();
    const detalle = crear("td", `${op.hora} ${op.medio}`);
    detalle.append(crear("small", op.tarjeta), crear("small", "RRN " + op.rrn));
    const importe = crear("td", formatear(op.monto), "numero");
    if (op.cuotas > 1) importe.append(crear("small", `${op.cuotas} cuotas`));
    const accion = crear("td");
    if (op.estadoPos === "AUTORIZADA") {
      const boton = crear("button", "Anular");
      boton.addEventListener("click", () => enviar("anular", { rrn: op.rrn }));
      accion.append(boton);
    }
    fila.append(detalle, importe, crear("td", op.estadoPos.replaceAll("_", " ")),
      crear("td", op.estadoProcesador.replaceAll("_", " ")), accion);
  });
  $("operaciones").replaceChildren(tabla);
}

/** Cada mensaje se puede desplegar para ver sus campos y la trama completa. */
function dibujarMensajes() {
  if (estado.mensajes.length === 0) {
    $("mensajes").replaceChildren(crear("p", "Todavía no se enviaron mensajes."));
    return;
  }
  const lista = [...estado.mensajes].reverse().map((m) => {
    const bloque = crear("details", "", m.entregado ? "mensaje" : "mensaje perdido");
    const sentido = m.haciaPos ? "POS ← Procesadora" : "POS → Procesadora";
    const perdido = m.entregado ? "" : "  ⚠ SE PERDIÓ";
    bloque.append(crear("summary", `${m.hora}  ${m.mti}  ${m.descripcion}  (${sentido})${perdido}`));
    const tabla = crearTabla(["Campo", "Nombre", "Valor"]);
    m.campos.forEach((c) => {
      const fila = tabla.insertRow();
      fila.append(crear("td", c.numero), crear("td", c.nombre), crear("td", c.valor));
    });
    bloque.append(tabla, crear("div", m.trama, "trama"));
    return bloque;
  });
  $("mensajes").replaceChildren(...lista);
}

function dibujarLiquidaciones() {
  if (estado.liquidaciones.length === 0) {
    $("liquidaciones").replaceChildren(
      crear("p", "Primero cierre el lote y después liquídelo para ver cuánto cobra el comercio."));
    return;
  }
  const tabla = crearTabla(["Lote", "Ventas", "Comisión", "IVA", "Neto", "Se acredita"]);
  estado.liquidaciones.forEach((l) => {
    const fila = tabla.insertRow();
    fila.append(crear("td", `${l.lote} (${l.cantidad})`));
    [l.bruto, l.comision, l.iva, l.neto].forEach((n) => fila.append(crear("td", formatear(n))));
    fila.append(crear("td", l.fechaPago));
  });
  $("liquidaciones").replaceChildren(tabla);
}

// ---------------------------------------------------------------- Base de datos (historial en disco)

/** Texto con un segundo renglón más chico, para no ensanchar las tablas. */
function celda(texto, debajo = "", clase = "") {
  const td = crear("td", texto, clase);
  if (debajo) td.append(crear("small", debajo));
  return td;
}

const estadoLegible = (e) => (e || "").replaceAll("_", " ");
const conSigno = (n) => (n > 0 ? "+" : n < 0 ? "−" : "") + formatear(Math.abs(n));

/** Qué columnas mostrar de cada tabla. Cada función recibe un registro y devuelve sus celdas. */
const COLUMNAS = {
  acciones: {
    titulos: ["Momento", "Acción", "Datos enviados", "Resultado"],
    fila: (r) => [
      celda(r.momento, r.sesion),
      celda(r.accion),
      celda(Object.entries(r.detalle).map(([k, v]) => `${k}: ${v}`).join(", ") || "—"),
      celda((r.exito ? "✔ " : "✘ ") + r.mensaje, r.codigo ? "Código " + r.codigo : ""),
    ],
  },
  transacciones: {
    titulos: ["Momento", "Operación", "Importe", "Estado POS", "Estado procesadora", "Respuesta"],
    fila: (r) => [
      celda(r.momento, r.sesion),
      celda(`${r.medio} ${r.tarjeta}`, `RRN ${r.rrn} · lote ${r.lote} · ${r.banco}`),
      celda(formatear(r.monto), r.cuotas > 1 ? `${r.cuotas} cuotas` : "", "numero"),
      celda(estadoLegible(r.estadoPos)),
      celda(estadoLegible(r.estadoProcesador)),
      celda(r.codigoRespuesta || "—", r.autorizacion ? "Aut. " + r.autorizacion : ""),
    ],
  },
  mensajes: {
    titulos: ["Momento", "Mensaje", "Sentido", "RRN", "Respuesta"],
    fila: (r) => {
      const mensaje = celda(`${r.mti} ${r.descripcion}`);
      const trama = crear("details");
      trama.append(crear("summary", "Ver trama"), crear("div", r.trama, "trama"));
      mensaje.append(trama);
      return [
        celda(r.momento, r.sesion),
        mensaje,
        celda(r.sentido, r.entregado ? "" : "⚠ SE PERDIÓ"),
        celda(r.rrn || "—"),
        celda(r.codigoRespuesta || "—"),
      ];
    },
  },
  saldos: {
    titulos: ["Momento", "Cliente", "Motivo", "Δ Disponible", "Δ Retenido", "Disponible", "Retenido"],
    fila: (r) => [
      celda(r.momento, r.sesion),
      celda(r.titular, `${r.tarjeta} · ${r.banco}`),
      celda(r.motivo),
      celda(conSigno(r.variacionDisponible), "", "numero"),
      celda(conSigno(r.variacionRetenido), "", "numero"),
      celda(formatear(r.disponible), "", "numero"),
      celda(formatear(r.retenido), "", "numero"),
    ],
  },
  liquidaciones: {
    titulos: ["Momento", "Lote", "Ventas", "Comisión", "IVA", "Neto", "Se acredita"],
    fila: (r) => [
      celda(r.momento, r.sesion),
      celda(`${r.lote} (${r.ventas})`),
      ...[r.bruto, r.comision, r.iva, r.neto].map((n) => celda(formatear(n), "", "numero")),
      celda(r.fechaPago.split("-").reverse().join("/")),
    ],
  },
};

let resumenBase = null;
let registrosBase = [];

/** Pide el resumen y la tabla elegida. Se llama al abrir la pestaña y después de cada acción. */
async function cargarBaseDatos() {
  resumenBase = await (await fetch("/api/datos")).json();
  if ($("tablaBase").options.length === 0) {
    resumenBase.tablas.forEach((t) => $("tablaBase").add(new Option(t.nombre, t.id)));
  }
  resumenBase.tablas.forEach((t, i) => { $("tablaBase").options[i].text = `${t.nombre} (${t.registros})`; });
  $("resumenBase").textContent =
    `Archivos en ${resumenBase.carpeta}. Sesión actual: ${resumenBase.sesion}.`;
  registrosBase = await (await fetch("/api/datos/" + $("tablaBase").value)).json();
  dibujarBaseDatos();
}

function dibujarBaseDatos() {
  const tabla = resumenBase.tablas.find((t) => t.id === $("tablaBase").value);
  $("descripcionTabla").textContent = tabla.registros > resumenBase.maximo
    ? `${tabla.descripcion}. Se muestran los ${resumenBase.maximo} más recientes de ${tabla.registros}.`
    : `${tabla.descripcion}.`;

  // Lista de sesiones: "actual" sigue a la sesión en curso aunque se reinicie el simulador.
  const elegida = $("sesionBase").value || "actual";
  const anteriores = [...new Set(registrosBase.map((r) => r.sesion))].filter((s) => s !== resumenBase.sesion);
  $("sesionBase").replaceChildren(
    new Option(`Sesión actual (${resumenBase.sesion})`, "actual"),
    new Option("Todas las sesiones", "*"),
    ...anteriores.map((s) => new Option(`Sesión ${s}`, s)));
  $("sesionBase").value = ["actual", "*", ...anteriores].includes(elegida) ? elegida : "actual";

  const filtro = $("sesionBase").value === "actual" ? resumenBase.sesion : $("sesionBase").value;
  const visibles = registrosBase.filter((r) => filtro === "*" || r.sesion === filtro);
  if (visibles.length === 0) {
    $("registrosBase").replaceChildren(crear("p", "No hay registros en esta tabla para la sesión elegida."));
    return;
  }
  const columnas = COLUMNAS[tabla.id];
  const html = crearTabla(columnas.titulos);
  visibles.forEach((r) => html.insertRow().append(...columnas.fila(r)));
  $("registrosBase").replaceChildren(html);
}

const pestanaBaseVisible = () => !$("basedatos").classList.contains("hidden");

function mostrarPestana(nombre) {
  document.querySelectorAll(".pestana").forEach((p) => {
    p.classList.toggle("active", p.dataset.pestana === nombre);
    $(p.dataset.pestana).classList.toggle("hidden", p.dataset.pestana !== nombre);
  });
  if (nombre === "basedatos") cargarBaseDatos().catch(console.error);
}

// ---------------------------------------------------------------- Conexión de los botones

document.querySelectorAll(".key-digit").forEach((b) =>
  b.addEventListener("click", () => presionarDigito(b.textContent)));
document.querySelectorAll(".pestana").forEach((p) =>
  p.addEventListener("click", () => mostrarPestana(p.dataset.pestana)));
document.querySelectorAll(".pos-method-tab").forEach((b) => b.addEventListener("click", () => {
  document.querySelectorAll(".pos-method-tab").forEach((otro) => otro.classList.toggle("active", otro === b));
  medio = b.dataset.medio;
  // Cambiar el medio obliga a pedir el PIN de nuevo, pero conserva el importe.
  paso = "MONTO";
  pin = "";
  $("aviso").textContent = "LISTO PARA COBRAR";
  dibujarVisor();
  dibujarTelefono();
}));

$("btnCorregir").addEventListener("click", corregir);
$("btnCancelar").addEventListener("click", cancelar);
$("btnEntrar").addEventListener("click", entrar);
$("btnPagarQr").addEventListener("click", pagarQr);
$("btnCortarTicket").addEventListener("click", () => { $("comprobante").textContent = ""; });
$("btnReimprimir").addEventListener("click", async () => {
  const r = await enviar("reimprimir");
  if (r?.exito) {
    $("comprobante").textContent = r.comprobante;
    $("comprobante").scrollTop = 0; // Que se vea la marca COPIA de arriba.
  }
});
$("tarjeta").addEventListener("change", () => {
  paso = "MONTO"; // Otra tarjeta, otro PIN.
  pin = "";
  $("cuotas").value = "1";
  dibujarVisor();
  dibujarTelefono();
});
$("escenario").addEventListener("change", (e) => enviar("escenario", { escenario: e.target.value }));
$("tablaBase").addEventListener("change", () => cargarBaseDatos().catch(console.error));
$("sesionBase").addEventListener("change", dibujarBaseDatos);
$("btnCerrarLote").addEventListener("click", () => enviar("cierre"));
$("btnLiquidar").addEventListener("click", async () => {
  const ultimoCerrado = estado.terminal.lote - 1;
  if (ultimoCerrado === 0) {
    $("aviso").textContent = "PRIMERO CIERRE EL LOTE";
    return;
  }
  const r = await enviar("liquidar", { lote: ultimoCerrado });
  if (r?.exito) mostrarPestana("liquidaciones");
});
$("btnReiniciar").addEventListener("click", async () => {
  await enviar("reiniciar");
  volverAlInicio();
});

function actualizarReloj() {
  const hora = new Date().toTimeString();
  $("reloj").textContent = hora.slice(0, 8);
  $("relojTelefono").textContent = hora.slice(0, 5);
}
setInterval(actualizarReloj, 1000);
actualizarReloj();

actualizar().catch((error) => {
  console.error(error);
  $("aviso").textContent = "SERVIDOR DETENIDO";
});
