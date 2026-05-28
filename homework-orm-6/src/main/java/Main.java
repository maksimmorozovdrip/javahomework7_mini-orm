import orm.annotation.Column;
import orm.annotation.Id;
import orm.annotation.Table;
import orm.repository.DBConfig;
import orm.repository.EntityManager;

import java.sql.Connection;
import java.sql.SQLException;


public class Main {
   public static void main(String[] args) throws SQLException {
        try(Connection connection = DBConfig.getConnection()){
            EntityManager entityManager = new EntityManager(connection);
            entityManager.createTable(Student.class);

            Student student1= new Student("Миша", 18, 7.9);
            Student student2= new Student("Гриша", 19, 6);
            Student student3= new Student("Петя", 18, 7);

            Long id1= entityManager.save(student1);
            Long id2= entityManager.save(student2);
            Long id3= entityManager.save(student3);

            System.out.println("id1 = " + id1);
            System.out.println("id2 = " + id2);
            System.out.println("id3 = " + id3);

            System.out.println("id1 = " + student1.getId());
            System.out.println("id1 = " + student2.getId());
            System.out.println("id1 = " + student3.getId());

        }


        }
    }

