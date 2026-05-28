package orm.core;

import orm.annotation.Column;
import orm.annotation.Id;
import orm.annotation.Table;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

public class EntityMetadata {
    public final String tableName;
    public final Field idField;
    public final String idColumnName;
    public final List<Field> columnFields;
    public final List<String> columnNames;

    private EntityMetadata(String tableName, Field idField, String idColumnName,
                           List<Field> columnFields, List<String> columnNames) {
        this.tableName = tableName;
        this.idField = idField;
        this.idColumnName = idColumnName;
        this.columnFields = columnFields;
        this.columnNames = columnNames;
    }

    public static EntityMetadata of(Class<?> clazz) {
        if (!clazz.isAnnotationPresent(Table.class)) {
            throw new OrmException("Класс " + clazz.getName() + " не помечен @Table");
        }
        Table tableAnn = clazz.getAnnotation(Table.class);
        String tableName = tableAnn.name().isEmpty()
                ? clazz.getSimpleName().toLowerCase()
                : tableAnn.name();

        Field idField = null;
        String idColumnName = null;
        List<Field> columnFields = new ArrayList<>();
        List<String> columnNames = new ArrayList<>();

        for (Field field : clazz.getDeclaredFields()) {
            field.setAccessible(true);
            if (field.isAnnotationPresent(Id.class)) {
                idField = field;
                if (field.isAnnotationPresent(Column.class)) {
                    String n = field.getAnnotation(Column.class).name();
                    idColumnName = n.isEmpty() ? field.getName() : n;
                } else {
                    idColumnName = field.getName();
                }
            } else if (field.isAnnotationPresent(Column.class)) {
                String n = field.getAnnotation(Column.class).name();
                columnFields.add(field);
                columnNames.add(n.isEmpty() ? field.getName() : n);
            }
        }

        if (idField == null) throw new OrmException("Нет поля с @Id в " + clazz.getName());
        return new EntityMetadata(tableName, idField, idColumnName, columnFields, columnNames);
    }
}