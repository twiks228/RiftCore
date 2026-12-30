package rift;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import java.util.*;

final class Guide {
    private static final TextColor BLUE=TextColor.color(0x66D9FF), VIOLET=TextColor.color(0xC4A7FF),
        GRAY=TextColor.color(0xABB6CA), GREEN=TextColor.color(0x76E5B5), GOLD=TextColor.color(0xFFD58C);
    private record Entry(String key,String title,String example){}
    private static String label(String key){
        return switch(key){
            case "@0" -> Ui.text("Overview","Обзор");
            case "@1" -> Ui.text("Load","Нагрузка");
            case "@2" -> Ui.text("Worlds","Миры");
            case "@3" -> Ui.text("Manage","Управление");
            case "@4" -> Ui.text("Server overview","Сводка сервера");
            case "@5" -> Ui.text("TPS and tick time","TPS и время тика");
            case "@6" -> Ui.text("World settings","Проверить настройки миров");
            case "@7" -> Ui.text("Command suggestions","Подсказки команд");
            case "@8" -> Ui.text("Version and author","Версия и автор");
            case "@9" -> Ui.text("Open profile menu","Открыть меню профилей");
            case "@10" -> Ui.text("Recent slow ticks","Последние долгие тики");
            case "@11" -> Ui.text("Metric history","История показателей");
            case "@12" -> Ui.text("Memory and garbage collection","Память и сборка мусора");
            case "@13" -> Ui.text("Player latency","Задержка игроков");
            case "@14" -> Ui.text("Benchmark result","Результат замера");
            case "@15" -> Ui.text("Start a 5–600 s sample","Начать замер, 5–600 с");
            case "@16" -> Ui.text("Stop sampling","Остановить замер");
            case "@17" -> Ui.text("Farm activity","Активность механизмов");
            case "@18" -> Ui.text("Chunks and entities","Чанки и сущности");
            case "@19" -> Ui.text("Region workers","Потоки очередей регионов");
            case "@20" -> Ui.text("Most active chunks","Где больше всего событий");
            case "@21" -> Ui.text("Plugins and chunk tickets","Плагины и их чанки");
            case "@22" -> Ui.text("Pregeneration progress","Ход генерации");
            case "@23" -> Ui.text("Start • world and radius in chunks","Запуск • мир и радиус в чанках");
            case "@24" -> Ui.text("pregen <world> <1..128>","pregen <мир> <1..128>");
            case "@25" -> Ui.text("Stop pregeneration","Остановить генерацию");
            case "@26" -> Ui.text("Current profile","Текущий профиль");
            case "@27" -> Ui.text("Change profile","Сменить профиль");
            case "@28" -> Ui.text("Back up settings","Архив настроек");
            case "@29" -> Ui.text("Save a report","Сохранить отчёт");
            case "@30" -> Ui.text("Reload settings","Перечитать настройки");
            case "language" -> Ui.text("English / Russian","Русский / English");
            case "advice" -> Ui.text("Performance advice","Рекомендации");
            default -> key;
        };
    }
    private static Entry read(String key,String title){return new Entry(key,title,null);}
    private static Entry edit(String key,String title,String example){return new Entry(key,title,example);}
    private static final String[] titles={"@0","@1","@2","@3"};
    private static final Entry[][] pages={
        {read("language","language"),read("status","@4"),read("tps","@5"),read("doctor","@6"),
         read("hints","@7"),read("version","@8"),read("menu","@9")},
        {read("spikes","@10"),read("history","@11"),read("memory","@12"),
         read("network","@13"),read("benchmark","@14"),edit("benchmark","@15","benchmark start 60"),
         edit("benchmark","@16","benchmark stop")},
        {read("farms","@17"),read("worlds","@18"),read("regions","@19"),read("advice","advice"),read("heatmap","@20"),
         read("plugins","@21"),read("pregen","@22"),edit("pregen","@23","@24"),
         edit("pregen","@25","pregen stop")},
        {read("profile","@26"),edit("profile","@27","profile VANILLA"),
         edit("backup","@28","backup"),edit("report","@29","report"),
         edit("reload","@30","reload")}
    };
    static final List<String> keys=java.util.stream.Stream.concat(java.util.stream.Stream.of("help"),
        Arrays.stream(pages).flatMap(Arrays::stream).map(Entry::key)).distinct().toList();

    static List<String> topics(){
        var values=new ArrayList<>(List.of("1","2","3","4"));
        values.addAll(keys);
        return values;
    }
    private static String explain(String key){
        return switch(key){
            case "language" -> Ui.text("Use /rift language en or ru. Changes the server-wide interface.","Выберите /rift language en или ru. Меняет язык для всех администраторов.");
            case "advice" -> Ui.text("Recommendations from measured tick, memory and event data.","Рекомендации по времени тиков, памяти и событиям.");
            case "benchmark" -> Ui.text("Measure normal activity for 5–600 seconds at 20 TPS. Run /rift benchmark again for the result.","Замер без создания нагрузки. 5–600 секунд при 20 TPS. Повторите /rift benchmark для результата.");
            case "pregen" -> Ui.text("Enter the world and radius in chunks around spawn. Radius 8 covers 17 × 17 chunks. Use /rift pregen stop to stop.","Укажите мир и радиус от спавна в чанках. Радиус 8 создаёт квадрат 17 × 17. Остановить — /rift pregen stop.");
            case "regions" -> Ui.text("Queue, route and sensor counters since server start.","Очереди, поиск пути и датчики. Счётчики накоплены с запуска сервера.");
            case "doctor" -> Ui.text("Server and world settings. Includes guidance on Mojang service timeouts.","Состояние сервера и миров. Подсказка по ошибкам служб Mojang.");
            case "hints" -> Ui.text("Set CLEAN, OFF or PAPER in config.yml, then run /rift reload.","В config.yml выберите CLEAN, OFF или PAPER. Примените через /rift reload.");
            case "profile","menu" -> Ui.text("Select background file workers. World view and simulation distances stay unchanged.","Выберите число потоков для фоновых операций с файлами. Обзор и симуляция не меняются.");
            case "spikes" -> Ui.text("Recent ticks above 50 ms. The p99 value covers 99% of sampled ticks.","Последние тики длиннее 50 мс. p99 — время, в которое уложились 99% измеренных тиков.");
            case "status","tps" -> Ui.text("At 20 TPS each tick has 50 ms. See /rift spikes for details.","При стандартных 20 TPS на один тик приходится 50 мс. Для подробностей откройте /rift spikes.");
            case "report" -> Ui.text("Save up to 600 samples in plugins/RiftCore. Review the report before sharing.","Сохранить до 600 замеров в папке plugins/RiftCore. Проверьте содержимое перед отправкой.");
            case "backup" -> Ui.text("Archive RiftCore settings and translations only. World and player data are excluded.","Архив только настроек и переводов RiftCore. Мир и данные игроков в него не входят.");
            case "reload" -> Ui.text("Reload settings. Changing suggestion mode refreshes the command list for all connected players.","Перечитать настройки RiftCore. При смене режима подсказок список команд обновится у всех.");
            case "farms" -> Ui.text("Signals, piston movement, spawns and the five busiest chunks over 200 ticks.","Сводка за 200 тиков. Сигналы, движения поршней, спавн и пять самых активных чанков.");
            case "heatmap" -> Ui.text("Chunks with the most redstone, piston and spawn events in the last interval.","Чанки с наибольшим количеством событий редстоуна, поршней и появления существ за интервал.");
            case "memory" -> Ui.text("JVM memory usage, write queue and cumulative garbage collection time.","Занятая память JVM, очередь записи и суммарное время сборок мусора.");
            case "plugins" -> Ui.text("Plugin versions and how many chunks they keep loaded.","Версии плагинов и количество удерживаемых ими чанков.");
            case "network" -> Ui.text("Player latency in milliseconds. High ping can occur even with stable TPS.","Задержки игроков в миллисекундах. Высокий пинг возможен даже при стабильных TPS.");
            case "history" -> Ui.text("Summary and the last three server samples.","Сводка и три последних замера сервера.");
            case "worlds" -> Ui.text("Online players, entities, chunks and active block entities per world.","По каждому миру показаны игроки, сущности, чанки и активные блоки.");
            case "version" -> Ui.text("Show the Minecraft version, build and author.","Показать версию Minecraft, сборку и автора.");
            default -> Ui.text("Choose a section or command.","Выберите раздел или команду.");
        };
    }
    static void detail(CommandSender sender,String name){
        String key=name.toLowerCase(Locale.ROOT);
        if(!keys.contains(key)||key.equals("help")){
            sender.sendMessage(Ui.text("Example  /rift help pregen   •   Pages  /rift help 1–4","Пример  /rift help pregen   •   Разделы  /rift help 1–4"));return;
        }
        sender.sendMessage(Component.text("◆  /rift "+key,VIOLET).decorate(TextDecoration.BOLD));
        sender.sendMessage(Component.text(explain(key),GRAY));
        for(Entry[] group:pages) for(Entry row:group) if(row.key().equals(key)){
            String action=row.example()==null?key:label(row.example());
            if(action.startsWith("pregen <")){
                String world=sender instanceof Player p?p.getWorld().getName():"world";
                action="pregen "+(world.matches("[A-Za-z0-9_.-]+")?world:"world")+" 8";
            }
            String cmd="/rift "+action;
            sender.sendMessage(Component.text("✎  "+cmd,GOLD)
                .append(Component.text("   "+label(row.title()),GRAY))
                .clickEvent(ClickEvent.suggestCommand(cmd))
                .hoverEvent(Component.text(Ui.text("Insert without sending","Вставить команду без отправки"),GREEN)));
        }
        sender.sendMessage(Component.text(Ui.text("‹  All sections","‹  Все разделы"),BLUE).clickEvent(ClickEvent.runCommand("/rift")));
    }
    private static Component shortcut(String title,String key){
        return Component.text("  [ "+title+" ]",BLUE).clickEvent(ClickEvent.runCommand("/rift "+key))
            .hoverEvent(Component.text("/rift "+key,GRAY));
    }
    static void dashboard(CommandSender sender,Rift owner){
        var server=owner.getServer();
        double ms=server.getAverageTickTime();
        Runtime rt=Runtime.getRuntime();
        int filled=Math.clamp((int)Math.round(ms/5),0,10);
        TextColor color=ms>50?GOLD:GREEN;
        sender.sendMessage(Component.text("◆  RiftCore",VIOLET).decorate(TextDecoration.BOLD)
            .append(Component.text("   DEV 18   •   "+owner.mode,GRAY)));
        sender.sendMessage(Component.text(Ui.text("Tick   ","Тик   "),GRAY).append(Component.text("▰".repeat(filled),color))
            .append(Component.text("▱".repeat(10-filled),GRAY))
            .append(Component.text(String.format(Locale.ROOT,Ui.text("   %.2f ms   •   %.2f TPS","   %.2f мс   •   %.2f TPS"),ms,server.getTPS()[0]),color)));
        sender.sendMessage(Component.text(Ui.text("Players  ","Игроки  ")+server.getOnlinePlayers().size()+Ui.text("   •   Worlds  ","   •   Миры  ")+server.getWorlds().size()
            +Ui.text("   •   Memory  ","   •   Память  ")+((rt.totalMemory()-rt.freeMemory())>>20)+" / "+(rt.maxMemory()>>20)+Ui.text(" MiB"," МиБ"),GRAY));
        sender.sendMessage(Component.text(Ui.text("Background workers  ","Фоновые потоки  ")+owner.workers.getCorePoolSize()+Ui.text("   •   Queue  ","   •   Очередь  ")+owner.workers.getQueue().size(),GRAY));
        if(owner.area!=null)sender.sendMessage(Component.text(Ui.text("Pregeneration  ","Генерация  ")+owner.area.getName()+"   "+owner.done+" / "+owner.total,GREEN));
        sender.sendMessage(shortcut(Ui.text("Spikes","Пики"),"spikes").append(shortcut(Ui.text("Regions","Регионы"),"regions")).append(shortcut(Ui.text("Measure","Замер"),"help benchmark")));
        if(!(sender instanceof Player))sender.sendMessage(owner.getRiftStatus());
    }
    static void services(CommandSender sender){
        sender.sendMessage(Component.text(Ui.text("Help  •  Mojang services","Справка  •  Службы Mojang"),VIOLET));
        sender.sendMessage(Component.text(Ui.text("Read timed out at discovery.minecraftservices.com means the remote service did not respond in time.","Read timed out у discovery.minecraftservices.com означает, что истекло время ожидания ответа."),GRAY));
        sender.sendMessage(Component.text(Ui.text("If this persists, check outbound HTTPS and proxy settings. Keep online-mode=true.","При повторении проверьте доступ сервера к HTTPS и настройки прокси. Сохраните online-mode=true."),GRAY));
    }
    static void explainRegions(CommandSender sender){
        sender.sendMessage(Component.text(Ui.text("◆  Regions and AI   •   since startup","◆  Регионы и AI   •   с запуска сервера"),VIOLET));
        sender.sendMessage(Component.text(Ui.text("aheadUsed counts accepted forecasts. chained counts queue continuations. sharedVerified counts shared routes accepted.","aheadUsed — принятые прогнозы. chained — продолжения очередей. sharedVerified — принятые общие маршруты."),GRAY));
        sender.sendMessage(Component.text(Ui.text("submitted counts background jobs, verified counts accepted results and repaired counts local re-sorts.","submitted — отправлено в фон. verified — принято после сверки. repaired — пересортировано."),GRAY));
    }
    static void show(CommandSender sender,String[] args){
        boolean player=sender instanceof Player;
        int page=0;
        if(args.length>1){
            if(!args[1].matches("[1-4]")){detail(sender,args[1]);return;}
            page=Integer.parseInt(args[1])-1;
        }
        sender.sendMessage(Component.text("◆ RiftCore",VIOLET).decorate(TextDecoration.BOLD)
            .append(Component.text("   /   "+label(titles[page])+"   "+(page+1)+"/4",BLUE)));
        Component nav=Component.empty();
        for(int i=0;i<titles.length;i++){
            String cmd="/rift help "+(i+1);
            nav=nav.append(Component.text((i+1)+" "+label(titles[i])+"  ",i==page?GREEN:GRAY)
                .clickEvent(ClickEvent.runCommand(cmd)).hoverEvent(Component.text(cmd)));
        }
        sender.sendMessage(nav.append(shortcut("EN / RU","language")));
        for(Entry entry:pages[page]){
            boolean draft=entry.example()!=null;
            String cmd="/rift "+(draft?label(entry.example()):entry.key());
            String label=player?(draft?label(entry.example()):entry.key()):cmd;
            Component info=Component.text("  [?]",VIOLET).hoverEvent(Component.text(explain(entry.key()),GRAY))
                .clickEvent(ClickEvent.runCommand("/rift help "+entry.key()));
            sender.sendMessage(Component.text(draft?"✎  ":"›  ",draft?GOLD:BLUE)
                .append(Component.text(label,draft?GOLD:BLUE))
                .append(Component.text("   "+label(entry.title()),GRAY))
                .hoverEvent(Component.text(cmd+"\n"+(draft?Ui.text("Insert in chat for review","Вставить в чат для проверки"):Ui.text("Open","Открыть")),GREEN))
                .clickEvent(draft?ClickEvent.suggestCommand(cmd):ClickEvent.runCommand(cmd))
                .append(player?info:Component.empty()));
        }
        sender.sendMessage(Component.text(player?Ui.text("› open   ✎ insert   [?] example","› открыть   ✎ вставить   [?] пример"):"/rift help <1–4>   •   /rift help pregen",VIOLET));
    }
}
