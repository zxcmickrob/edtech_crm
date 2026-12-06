# EdTech CRM

Веб-приложение для онлайн-школы: учёт учеников, расписание занятий, проверка чеков об оплате и расчёт зарплат преподавателей (Java 25, Jakarta Servlets, JDBC, MySQL 8, HTML/CSS/JS).

## Требования

- JDK 25
- Apache Maven 3.9+
- Apache Tomcat 10+
- MySQL 8

## Запуск проекта

1. Создайте базу данных `edtech_crm` и таблицы из скрипта `sql/schema.sql`:

```bash
mysql -u root -p < sql/schema.sql
```

2. Проверьте параметры подключения к MySQL в файле `src/main/resources/db.properties`:

```properties
db.url=jdbc:mysql://localhost:3306/edtech_crm?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC
db.user=root
db.password=root
```

3. Соберите WAR-архив:

```bash
mvn clean package
```

4. Поместите `target/edtech_crm.war` в папку `webapps/` сервера Apache Tomcat (или запустите проект в IDE через Smart Tomcat) и откройте в браузере:

```text
http://localhost:8080/edtech_crm/
```

Загруженные файлы чеков сохраняются в каталог `~/edtech_uploads`.

## Тестовые учётные записи

При первом запуске на пустой таблице `users` автоматически создаются три аккаунта:

| Роль | Логин | Пароль |
| :--- | :--- | :--- |
| Директор | `director` | `director123` |
| Преподаватель | `tutor` | `tutor123` |
| Менеджер | `manager` | `manager123` |
