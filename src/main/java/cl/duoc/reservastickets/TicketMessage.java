package cl.duoc.reservastickets;
public record TicketMessage(String messageId, String operacion, String ticketId,
        Long reservaId, Long eventoId, String usuario, String nombreArchivo,
        String detalle, String claveS3, String fechaGeneracion) {
    static TicketMessage from(Ticket t, String operacion) {
        return new TicketMessage(java.util.UUID.randomUUID().toString(), operacion,
            t.id, t.reservaId, t.eventoId, t.usuario, t.nombreArchivo,
            t.detalle, t.claveS3, String.valueOf(t.fechaGeneracion));
    }
    void validar() {
        if (messageId == null || messageId.isBlank() || ticketId == null || ticketId.isBlank()
                || operacion == null || !java.util.Set.of("GENERAR", "SUBIR", "MODIFICAR", "ELIMINAR").contains(operacion)
                || reservaId == null || eventoId == null || usuario == null || usuario.isBlank())
            throw new IllegalArgumentException("Mensaje de ticket incompleto");
    }
}
