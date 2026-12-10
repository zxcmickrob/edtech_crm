# EdTech CRM

Веб-приложение для автоматизации работы онлайн-школы: учёт учеников, недельное расписание занятий и свободных окон, запись на пробные уроки, проверка чеков об оплате и расчёт зарплат преподавателей.

**Стек:** Java 25, Jakarta Servlets 5.0, JDBC (HikariCP), MySQL 8, Jackson, jBCrypt, HTML5 / CSS3 / JavaScript (Fetch API).

## Требования

- **JDK 25** (для 21 нужно изменить 25 на 21 в pom.xml)
- **Apache Maven 3.9+** (или встроенный Maven в IDE)
- **Apache Tomcat 10+** *(используется `jakarta.servlet`, Tomcat 9 не подойдёт)*
- **MySQL 8**

---

## 1. Создание базы данных

Схема базы данных `edtech_crm` (7 таблиц: `users`, `students`, `schedules`, `availability`, `payouts`, `lessons`, `payments`) описана в файле `sql/schema.sql`.

### Через MySQL Workbench

1. Подключитесь к локальному серверу MySQL в **MySQL Workbench**.
2. Откройте скрипт: **File → Open SQL Script...** (`Ctrl + Shift + O`) и выберите `sql/schema.sql`.
3. Выполните весь скрипт кнопкой **Execute** (значок молнии или `Ctrl + Shift + Enter`).
4. Обновите список схем слева — появится база `edtech_crm` с 7 таблицами.

### Через консоль MySQL (терминал)

1. Откройте **MySQL 8.0 Command Line Client** (или выполните в терминале `mysql -u root -p`) и введите пароль от MySQL.
2. Выполните скрипт по **полному пути** к файлу `sql/schema.sql` (используйте прямые слеши `/`):

```sql
SET NAMES utf8mb4;
SOURCE C:/Users/<ВашеИмя>/OpenIDEProjects/edtech_crm/sql/schema.sql;
```

*(На Linux / macOS аналогично: `SOURCE /полный/путь/к/edtech_crm/sql/schema.sql;`.)*

3. Проверьте, что все 7 таблиц создались:

```sql
USE edtech_crm;
SHOW TABLES;
```

---

## 2. Настройка подключения к БД

Файл `db.properties` добавлен в `.gitignore`, чтобы пароли не попадали в репозиторий.

1. Скопируйте файл `src/main/resources/db.properties.example` и переименуйте копию в `src/main/resources/db.properties`.
2. Укажите логин и пароль вашего локального MySQL:

```properties
db.url=jdbc:mysql://localhost:3306/edtech_crm?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC
db.user=root
db.password=ваш_пароль
```

---

## 3. Запуск приложения

### Вариант 1. Через Smart Tomcat в OpenIDE / IntelliJ IDEA

1. Откройте проект в IDE и дождитесь загрузки зависимостей Maven (`pom.xml`).
2. Установите плагин **Smart Tomcat** (если ещё не установлен).
3. Создайте конфигурацию запуска: **Run → Edit Configurations... → `+` → Smart Tomcat**:
   - **Tomcat Server:** путь к папке Apache Tomcat 10+
   - **Deployment Directory:** `src/main/webapp`
   - **Context Path:** `/edtech_crm`
   - **Server Port:** `8080`
4. Запустите конфигурацию и откройте в браузере:
   ```text
   http://localhost:8080/edtech_crm/
   ```

### Вариант 2. Сборка WAR-архива и запуск в Tomcat вручную

1. Соберите WAR-архив из корня проекта (через терминал или вкладку **Maven → Lifecycle → package** в IDE):
   ```bash
   mvn clean package
   ```
   Готовый архив появится по пути `target/edtech_crm.war`.
2. Скопируйте `target/edtech_crm.war` в каталог `webapps/` вашего Apache Tomcat 10+.
3. Запустите Tomcat:
   - Windows: `bin\startup.bat`
   - Linux / macOS: `./bin/startup.sh`
4. После автоматической распаковки архива откройте:
   ```text
   http://localhost:8080/edtech_crm/
   ```
   *(Для остановки используйте `bin\shutdown.bat` или `./bin/shutdown.sh`.)*

---

## Тестовые аккаунты

При первом запуске на пустой таблице `users` слушатель `AppLife` автоматически создаёт три учётные записи (пароли сохраняются в БД в виде BCrypt-хешей):

| Роль | Логин | Пароль |
| :--- | :--- | :--- |
| Директор | `director` | `director123` |
| Преподаватель | `tutor` | `tutor123` |
| Менеджер | `manager` | `manager123` |

---

## Загруженные чеки

Файлы чеков (`JPG`, `PNG`, `WEBP`, `PDF`, до 5 МБ) сохраняются вне папки Tomcat, чтобы не пропадать при пересборке WAR:
- Windows: `C:\Users\<ИмяПользователя>\edtech_uploads`
- Linux / macOS: `~/edtech_uploads`
