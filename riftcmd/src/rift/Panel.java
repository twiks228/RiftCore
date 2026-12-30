package rift;
import com.sun.net.httpserver.*;
import java.net.*;
import java.util.function.Supplier;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class Panel implements AutoCloseable {
    final HttpServer server;
    Panel(int port,Supplier<String> metrics)throws IOException{
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),8);
        server.createContext("/",e->{
            try(e){
                String html=render(metrics.get());byte[] body=html.getBytes(StandardCharsets.UTF_8);
                e.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");
                e.getResponseHeaders().set("Cache-Control","no-store");
                e.sendResponseHeaders(200,body.length);e.getResponseBody().write(body);
            }
        });
        server.start();
    }
    static String render(String value){String data=value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
                String html="""
                <!doctype html><meta charset=utf-8><meta http-equiv=refresh content=3>
                <meta name=viewport content="width=device-width, initial-scale=1">
                <title>RiftCore • Live</title>
                <style>body{background:#0b0c19;color:#eef;font:18px system-ui;margin:6vw}
                h1{font-size:clamp(38px,7vw,80px);background:linear-gradient(110deg,#b879ff,#40dcff);background-clip:text;color:transparent}
                main{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:15px}
                section{padding:24px;border:1px solid #39375d;background:#17192e;border-radius:16px}
                small{color:#64deff;letter-spacing:3px}</style>
                <small>STANDARD / LOCAL • LIVE</small><h1>RiftCore</h1><main><section>
                """+data.replace(" | ","</section><section>")+"</section></main>";
                 return html;} public void close(){server.stop(0);}
}

