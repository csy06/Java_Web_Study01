import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 第 2 课：最小的「待办清单」Java Web 项目*
 * 运行方式：在本目录（2）下执行   java App.java
 * 然后浏览器打开 <a href="http://localhost:8080">localhost:8080</a>*
 * 整个网站只有 4 样东西，你只要看懂这 4 块，Java Web 的骨架就懂了：
 *   ① 数据长什么样  —— Todo 类（有 id 和 text）
 *   ② 数据存在哪    —— List<Todo>（放内存里，关掉程序就没了）
 *   ③ 后端接口      —— GET /api/todos 读全部，POST /api/todos 加一条
 *   ④ 前端页面      —— index.html：调接口，把数据画成列表
 */
public class App {

    // ============================================================
    // ① 数据长什么样：一个 Todo 就是「编号 + 内容」
    // ============================================================
    static class Todo {
        int id;        // 编号，不重复
        String text;   // 待办内容

        Todo(int id, String text) {
            this.id = id;
            this.text = text;
        }
    }

    // ============================================================
    // ② 数据存在哪：用 List 当"数据库"（下一课再换成 MySQL）
    // ============================================================
    static List<Todo> todos = new ArrayList<>();   // 装所有待办
    static int nextId = 1;                         // 自增编号，每加一条 +1

    // ============================================================
    // ③ 启动：程序从这里开始跑
    // ============================================================
    public static void main(String[] args) throws IOException {
        // 先放 3 条初始数据，不然页面打开是空的，看不出效果
        addTodo("跑通这个项目");
        addTodo("看懂 index.html 里的 fetch");
        addTodo("自己动手加一个删除按钮");
        addTodo("我的第一条测试数据");

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        // 两条路由：浏览器访问哪个地址，就走哪个方法
        server.createContext("/", App::page);          // 访问 /          → 返回网页
        server.createContext("/api/todos", App::api);// 访问 /api/todos → 返回数据
//        server.createContext("/api/send", App::toJson);

        server.start();

        System.out.println("已启动 → http://localhost:8080");
        System.out.println("按 Ctrl + C 停止");
    }

    // ============================================================
    // ④-1 处理网页请求：把 index.html 读出来，原样发给浏览器
    // ============================================================
    static void page(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (!path.equals("/")) {                    // 访问 /abc 这种不存在的路径
            send(ex, 404, "text/plain; charset=utf-8", "没有这个页面");
            return;
        }

        try {
            // Files.readString：一次性把文件内容读成一个字符串（IO + 异常处理的实战）
            String html = Files.readString(Path.of("index.html"), StandardCharsets.UTF_8);
            send(ex, 200, "text/html; charset=utf-8", html);
        } catch (IOException e) {
            // 文件读不到时不要让程序崩掉，给一句人能看懂的提示
            send(ex, 500, "text/plain; charset=utf-8",
                    "读不到 index.html：请确认命令行是在 2 这个目录里启动的");
        }
    }

    // ============================================================
    // ④-2 处理数据请求：GET 读全部，POST 加一条
    // ============================================================
    static void api(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();     // GET 还是 POST

        // --- GET：把所有 Todo 拼成 JSON 数组返回 ---
        if (method.equals("GET")) {

            String keyword = "";//建立空的key。如果后面有内容再使用if填写上去
            String query = ex.getRequestURI().getQuery();// 地址 ? 后面的部分，如 "keyword=牛奶"，没有则是 null

            // 有搜索词，但这条不包含它 → 跳过
            if (query != null && query.startsWith("keyword=")) {
                keyword = query.substring("keyword=".length());
            }

            // 2. 拼 JSON 数组，只拼符合条件的
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (int i = 0; i < todos.size(); i++) {

                Todo t = todos.get(i);
                if (!keyword.isEmpty() && !t.text.contains(keyword)) {
                    continue;//跳过的是for循环不是if语句
                }
                if (!first){
                    sb.append(",");
                }
                first = false;
                sb.append(toJson(t));
            }

            sb.append("]");

            send(ex, 200, "application/json; charset=utf-8", sb.toString());
            return;
        }

        // --- POST：请求体里就是一条纯文本，例如 "买牛奶" ---
        if (method.equals("POST")) {
            String text = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) {
                send(ex, 400, "application/json; charset=utf-8", "{\"error\":\"内容不能为空\"}");
                return;
            }
            Todo t = addTodo(text);                // 存进 List
            send(ex, 200, "application/json; charset=utf-8", toJson(t));
            return;
        }

        // --- DEL：从 ?id=2 里取 id，删掉 ---
        if (method.equals("DELETE")) {
            String query = ex.getRequestURI().getQuery();
            if (query == null || !query.startsWith("id=")) {
                send(ex,400,"application/json; charset=utf-8","{\"error\":\"缺少id参数\"}");
                return;
            }

            int id = Integer.parseInt(query.substring(3));
            boolean removed = todos.removeIf(t -> t.id == id);
            if (!removed) {
                send(ex,404,"application/json; charset=utf-8","{\"error\":\"没有这条数据\"}");
                return;
            }
            send(ex,200,"application/json; charset=utf-8","{\"ok\":true}");
            return;


        }

        // --- 其他方法（PUT / DELETE ...）暂不支持 ---
        send(ex, 405, "application/json; charset=utf-8", "{\"error\":\"只支持 GET 和 POST\"}");
    }

    // ============================================================
    // 工具方法：加一条待办
    // ============================================================
    static Todo addTodo(String text) {
        Todo t = new Todo(nextId, text);
        nextId++;              // 编号 +1
        todos.add(t);          // 放进 List
        System.out.println("新增 → #" + t.id + " " + t.text + "，当前共 " + todos.size() + " 条");
        return t;
    }

    // ============================================================
    // 工具方法：一个 Todo 对象 → 一段 JSON 字符串
    // 例如：{"id":1,"text":"跑通这个项目"}
    // 故意手拼、不用任何库，让你看清 JSON 到底是什么
    // ============================================================
    static String toJson(Todo t) {
        return "{\"id\":" + t.id + ",\"text\":\"" + t.text + "\"}";
    }

    // ============================================================
    // 工具方法：统一给浏览器回话（每个接口都要用，所以抽出来）
    // try (...) 括号里的东西用完自动关闭 —— 这就是 try-with-resources
    // ============================================================
    static void send(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
