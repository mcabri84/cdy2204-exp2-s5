package cl.duoc.reservastickets;
import java.sql.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
class OracleTicketStoreTests {
    @Test void jdbcStoresPayloadInSeparateTable() throws Exception {
        // H2 verifica JDBC y el contenido; no acredita conexion a Oracle Cloud.
        String url="jdbc:h2:mem:oracle-store;MODE=Oracle;DB_CLOSE_DELAY=-1";
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            s.execute("CREATE TABLE TICKETS_ASINCRONOS_S8 (MESSAGE_ID VARCHAR(36) PRIMARY KEY,TICKET_ID VARCHAR(36),OPERACION VARCHAR(20),EVENTO_ID BIGINT,USUARIO VARCHAR(255),PAYLOAD CLOB)");
        }
        var mapper=JsonMapper.builder().build();
        var store=new OracleTicketStore(url,"sa","",mapper);
        var message=new TicketMessage("id-mensaje","GENERAR","id-ticket",1L,2L,"usuario","ticket.pdf",null,null,"2026-12-12T12:00:00");
        store.guardar(message);
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement();var r=s.executeQuery("SELECT * FROM TICKETS_ASINCRONOS_S8")) {
            assertTrue(r.next());assertEquals("id-ticket",r.getString("TICKET_ID"));
            assertEquals(message,mapper.readValue(r.getString("PAYLOAD"),TicketMessage.class));
            assertFalse(r.next());
        }
    }
    @Test void missingCloudConfigurationDoesNotPretendToPersist() {
        var store=new OracleTicketStore("","","",JsonMapper.builder().build());
        var message=new TicketMessage("id","GENERAR","ticket",1L,2L,"usuario","ticket.pdf",null,null,"fecha");
        assertThrows(SQLException.class,()->store.guardar(message));
    }
}
