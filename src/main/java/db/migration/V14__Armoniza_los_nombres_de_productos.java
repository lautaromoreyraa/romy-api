package db.migration;

import com.catalogo.api.util.NombreDeProductoUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V14__Armoniza_los_nombres_de_productos extends BaseJavaMigration {

    private static final int LARGO_DEL_NOMBRE = 150;

    @Override
    public void migrate(Context context) throws Exception {
        Connection conexion = context.getConnection();
        Map<Long, String> cambios = new LinkedHashMap<>();
        try (Statement consulta = conexion.createStatement();
                ResultSet filas = consulta.executeQuery("SELECT id, name FROM product")) {
            while (filas.next()) {
                String actual = filas.getString("name");
                String armonizado = recortar(NombreDeProductoUtil.armonizar(actual));
                if (armonizado != null && !armonizado.isEmpty() && !armonizado.equals(actual)) {
                    cambios.put(filas.getLong("id"), armonizado);
                }
            }
        }
        try (PreparedStatement actualizar = conexion.prepareStatement("UPDATE product SET name = ? WHERE id = ?")) {
            for (Map.Entry<Long, String> cambio : cambios.entrySet()) {
                actualizar.setString(1, cambio.getValue());
                actualizar.setLong(2, cambio.getKey());
                actualizar.addBatch();
            }
            actualizar.executeBatch();
        }
    }

    private static String recortar(String nombre) {
        return nombre == null || nombre.length() <= LARGO_DEL_NOMBRE ? nombre : nombre.substring(0, LARGO_DEL_NOMBRE).strip();
    }
}
