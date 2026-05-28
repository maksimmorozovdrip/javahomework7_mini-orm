package orm.repository;

import orm.annotation.Column;
import orm.annotation.Id;
import orm.annotation.Table;
import orm.core.OrmException;
import orm.core.EntityMetadata;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.lang.reflect.Field;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EntityManager {
    private final Connection connection;
    private final Map<Class<?>, EntityMetadata> cache = new ConcurrentHashMap<>();


    public EntityManager(Connection connection) {
        this.connection = connection;
    }

    private EntityMetadata meta(Class<?> clazz) {
        // создает кэш под класс, если класс раньше не был кэширован
        return cache.computeIfAbsent(clazz, EntityMetadata::of);
    }
    private String getColumnName(Field field) {
        if (field.isAnnotationPresent(Column.class)) {
            String name = field.getAnnotation(Column.class).name();
            return name.isEmpty() ? field.getName() : name;
        }
        return field.getName();
    }

    private String getSqlType(Class<?> type) {
        if (type == Long.class || type == long.class) return "BIGINT";
        if (type == Integer.class || type == int.class) return "INT";
        if (type == Double.class || type == double.class) return "DOUBLE";
        if (type == Boolean.class || type == boolean.class) return "BOOLEAN";
        if (type == String.class) return "VARCHAR(255)";
        if (type == LocalDate.class) return "DATE";
        throw new OrmException("Неподдерживаемый тип: " + type.getName());
    }

    private void setParam(PreparedStatement stmt, int idx, Field field, Object entity)
            throws SQLException, IllegalAccessException {
        Object value = field.get(entity);
        if (value instanceof LocalDate) {
            stmt.setDate(idx, Date.valueOf((LocalDate) value));
        } else {
            stmt.setObject(idx, value);
        }
    }

    private Object readValue(ResultSet rs, String colName, Class<?> fieldType)
            throws SQLException {
        if (fieldType == LocalDate.class) {
            Date d = rs.getDate(colName);
            return d == null ? null : d.toLocalDate();
        }
        return rs.getObject(colName);
    }


    public void createTable(Class<?> clazz) throws SQLException {
        if (!clazz.isAnnotationPresent(Table.class)) {
            throw new OrmException("Класс " + clazz.getName() + " не помечен как @table");
        }
        Table tableAnn = clazz.getAnnotation(Table.class);
        String tableName = tableAnn.name().isEmpty() ? clazz.getSimpleName().toLowerCase() : tableAnn.name();

        Field idField = null;
        List<Field> columnFields = new ArrayList<>();
        for (Field field : clazz.getDeclaredFields()) {
            if (field.isAnnotationPresent(Id.class)) {
                idField = field;
            }
            if (field.isAnnotationPresent(Column.class)) {
                columnFields.add(field);
            }
        }

        if (idField == null) {
            throw new OrmException("В классе нет поля с Id");
        }

        String idColName = getColumnName(idField);
        StringBuilder sql = new StringBuilder();
        sql.append("CREATE TABLE IF NOT EXISTS ").append(tableName).append(" (");
        sql.append(idColName).append(" BIGINT AUTO_INCREMENT PRIMARY KEY");
        for (Field field : columnFields) {
            String colName = getColumnName(field);
            String sqltype = getSqlType(field.getType());
            sql.append(", ").append(colName).append(" ").append(sqltype);
        }
        sql.append(")");
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql.toString());
        } catch (SQLException e) {
            throw new OrmException("Ошибка при создании таблицы" + e.getMessage(), e);
        }
    }

    public Long save(Object entity) throws SQLException {
        Class<?> clazz = entity.getClass();

        Table tableAnn = clazz.getAnnotation(Table.class);
        String tableName = tableAnn.name().isEmpty()
                ? clazz.getSimpleName().toLowerCase()
                : tableAnn.name();

        Field idField = null;
        List<Field> columnFields = new ArrayList<>();

        for (Field field : clazz.getDeclaredFields()) {
            if (field.isAnnotationPresent(Id.class)) {
                idField = field;
            } else if (field.isAnnotationPresent(Column.class)) {
                columnFields.add(field);
            }
        }

        StringBuilder cols = new StringBuilder();
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < columnFields.size(); ++i) {
            if (i > 0) {
                cols.append(", ");
                placeholders.append(", ");
            }
            cols.append(getColumnName(columnFields.get(i)));
            placeholders.append("?");
        }
        String sql = "INSERT INTO " + tableName + " (" + cols + ") " + "VALUES" + " (" + placeholders + ") ";
        try (PreparedStatement stmt = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            for (int i = 0; i < columnFields.size(); i++) {
                Field field = columnFields.get(i);
                field.setAccessible(true);
                setParam(stmt, i+1,field, entity);
            }

            stmt.executeUpdate();

            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    Long generatedId = rs.getLong(1);
                    idField.setAccessible(true);
                    idField.set(entity, generatedId);
                    return generatedId;
                }
            }
        } catch (IllegalAccessException | SQLException e) {
            throw new OrmException("Ошибка save: " + e.getMessage(), e);
        }
        throw new OrmException("Не удалось получить сгенерированный id");
    }

    public <T> Optional<T> findById(Class<T> clazz, Long id) {
        EntityMetadata m = meta(clazz);
        StringBuilder sql = new StringBuilder("SELECT ").append(m.idColumnName);
        for (String col : m.columnNames) sql.append(", ").append(col);
        sql.append(" FROM ").append(m.tableName)
                .append(" WHERE ").append(m.idColumnName).append(" = ?");

        try (PreparedStatement stmt = connection.prepareStatement(sql.toString())) {
            stmt.setLong(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                T entity = clazz.getDeclaredConstructor().newInstance();
                m.idField.set(entity, rs.getObject(m.idColumnName));
                for (int i = 0; i < m.columnFields.size(); i++) {
                    Field f = m.columnFields.get(i);
                    f.set(entity, readValue(rs, m.columnNames.get(i), f.getType()));
                }
                return Optional.of(entity);
            }
        } catch (SQLException | ReflectiveOperationException e) {
            throw new OrmException("Ошибка findById: " + e.getMessage(), e);
        }
    }
    public <T> List<T> findAll(Class<T> clazz) {
        //берем кэш из мапы, если кэша нет, кэшируем
        EntityMetadata m = meta(clazz);
        StringBuilder sql = new StringBuilder("SELECT ").append(m.idColumnName);
        for (String col : m.columnNames) {
            sql.append(", ").append(col);
        }
        sql.append(" FROM ").append(m.tableName);

        List<T> result = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(sql.toString());
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                T entity = clazz.getDeclaredConstructor().newInstance();
                m.idField.set(entity, rs.getObject(m.idColumnName));
                for (int i = 0; i < m.columnFields.size(); i++) {
                    Field f = m.columnFields.get(i);
                    f.set(entity, readValue(rs, m.columnNames.get(i), f.getType()));
                }
                result.add(entity);
            }
        } catch (SQLException | ReflectiveOperationException e) {
            throw new OrmException("Ошибка findAll: " + e.getMessage(), e);
        }
        return result;
    }


}
