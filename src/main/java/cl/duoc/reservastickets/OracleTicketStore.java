package cl.duoc.reservastickets;
import java.sql.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;
@Repository
public class OracleTicketStore {
    private final String url, user, password;
    private final ObjectMapper mapper;
    public OracleTicketStore(@Value("${app.oracle.url:}") String url,
            @Value("${app.oracle.username:}") String user,
            @Value("${app.oracle.password:}") String password, ObjectMapper mapper) {
        this.url=url; this.user=user; this.password=password; this.mapper=mapper;
    }
    public void guardar(TicketMessage message) throws SQLException {
        message.validar();
        if (url.isBlank()) throw new SQLException("Oracle Cloud no configurado");
        try (Connection connection=DriverManager.getConnection(url,user,password)) {
            try (PreparedStatement statement=connection.prepareStatement(
                "INSERT INTO TICKETS_ASINCRONOS_S8 (MESSAGE_ID,TICKET_ID,OPERACION,EVENTO_ID,USUARIO,PAYLOAD) VALUES (?,?,?,?,?,?)")) {
                statement.setString(1,message.messageId()); statement.setString(2,message.ticketId());
                statement.setString(3,message.operacion()); statement.setLong(4,message.eventoId());
                statement.setString(5,message.usuario()); statement.setString(6,mapper.writeValueAsString(message));
                statement.executeUpdate();
            } catch (SQLException ex) {
                if (ex.getErrorCode()!=1) throw ex;
                // ORA-00001: mensaje persistido en una entrega anterior.
            }
        }
    }
}
