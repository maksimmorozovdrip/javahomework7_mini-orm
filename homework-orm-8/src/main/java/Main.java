import orm.repository.DBConfig;
import orm.repository.EntityManager;

import java.sql.Connection;
import java.time.LocalDate;
import java.util.Optional;

public class Main {
    public static void main(String[] args) throws Exception {
        try (Connection conn = DBConfig.getConnection()) {
            EntityManager em = new EntityManager(conn);
            em.createTable(Student.class);

            Student s1 = new Student("Иван",     20, 4.5, LocalDate.of(2022, 9, 1));
            Student s2 = new Student("Мария",   21, 4.8, LocalDate.of(2021, 9, 1));
            Student s3 = new Student("Алексей", 19, 3.9, LocalDate.of(2023, 9, 1));
            em.save(s1);
            em.save(s2);
            em.save(s3);
            System.out.println("Сохранено: " + s1);
            System.out.println("Сохранено: " + s2);
            System.out.println("Сохранено: " + s3);


            //создали класс на основе данных из таблицы
            System.out.println("findById(2): " + em.findById(Student.class, 2L)  + "\n");

            //преобразовали все данные в классы
            System.out.println("findAll:");
            em.findAll(Student.class).forEach(s -> System.out.println("  " + s));
            System.out.println("\n");


            //вывод несуществующего айди
            Optional<Student> notFound = em.findById(Student.class, 999L);
            System.out.println("\nfindById(999): " + notFound);
        }
    }
}