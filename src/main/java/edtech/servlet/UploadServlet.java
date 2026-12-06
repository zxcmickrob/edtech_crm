package edtech.servlet;

import edtech.model.Role;
import edtech.model.User;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@WebServlet("/api/uploads/*")
public class UploadServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.MANAGER) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        String pathInfo = req.getPathInfo();
        if (pathInfo == null || pathInfo.length() <= 1) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        // Берём только имя файла (защита от ../../)
        String fileName = Paths.get(pathInfo.substring(1)).getFileName().toString();
        Path file = PaymentServlet.UPLOAD_DIR.resolve(fileName);
        if (!Files.exists(file)) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String mime = Files.probeContentType(file);
        resp.setContentType(mime != null ? mime : "application/octet-stream");
        Files.copy(file, resp.getOutputStream());
    }
}