package rift;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.lang.management.ManagementFactory;
import static rift.Governor.*;

public final class Rift extends JavaPlugin implements Listener {
    final Governor g=new Governor();



    final Properties lang=new Properties();
    final List<String> log=new ArrayList<>();
    final Map<UUID,Inventory> menus=new HashMap<>();
    final int cpu=Runtime.getRuntime().availableProcessors();
    final ThreadPoolExecutor workers=new ThreadPoolExecutor(1,4,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32));
    Mode mode;
    enum Hints { CLEAN, OFF, PAPER }
    private volatile Hints hints=Hints.CLEAN;

    Panel panel;
    volatile String status="RiftCore";
    volatile long heartbeat;
    ScheduledExecutorService watchdog;
    World area;
    int x,z,r,done,total;
    long started;
    CompletableFuture<Chunk> pending;
    String t(String key){return lang.getProperty(key,key);}
    private final Monitor monitor=new Monitor(this);
    private org.bukkit.configuration.file.YamlConfiguration settings;
    public String getRiftStatus(){return status+" | "+monitor.details();}
    private void readSettings(){
        try{
            var cfg=new org.bukkit.configuration.file.YamlConfiguration();
            cfg.load(new File(getDataFolder(),"config.yml"));
            Mode next=Mode.valueOf(cfg.getString("profile","VANILLA"));
            // Bukkit YAML resolves an unquoted OFF to Boolean.FALSE.
            Hints nextHints=Boolean.FALSE.equals(cfg.get("command-hints")) ? Hints.OFF
                : Hints.valueOf(cfg.getString("command-hints","CLEAN").toUpperCase(Locale.ROOT));
            int view=cfg.getInt("custom-view",7);
            int port=cfg.getInt("port",8787);
            if(view<3||view>32||port<1||port>65535)throw new IllegalArgumentException("custom-view 3..32, port 1..65535");
            if(cfg.contains("panel")&&!cfg.isBoolean("panel")||cfg.contains("port")&&!cfg.isInt("port")||cfg.contains("custom-view")&&!cfg.isInt("custom-view"))throw new IllegalArgumentException("Invalid YAML type");
            Game.valueOf(cfg.getString("game","SURVIVAL"));
            var worlds=cfg.getConfigurationSection("worlds");
            if(worlds!=null)for(String w:worlds.getKeys(false))Game.valueOf(worlds.getString(w+".game",cfg.getString("game","SURVIVAL")));
            String locale=cfg.getString("language","en");
            if(!locale.matches("[a-zA-Z_-]{2,16}"))throw new IllegalArgumentException("language");
            Properties messages=new Properties();
            for(String file:List.of("en",locale)){
                try(var in=Files.newBufferedReader(getDataFolder().toPath().resolve(file+".properties"))){messages.load(in);}
            }
            Panel replacement=null;
            if(cfg.getBoolean("panel",false)){
                replacement=panel!=null&&panel.server.getAddress().getPort()==port?panel:new Panel(port,this::getRiftStatus);
            }
            if(panel!=null&&panel!=replacement)panel.close();
            Ui.select(locale);panel=replacement;settings=cfg;mode=next;hints=nextHints;lang.clear();lang.putAll(messages);

        }catch(Exception ex){throw new IllegalStateException("RiftCore config: "+ex.getMessage(),ex);}
    }
    void backup(CommandSender sender){
        Path root=getDataFolder().toPath();
        String name="rift-config-"+System.currentTimeMillis()+".zip";
        workers.execute(()->{
            try(var paths=Files.list(root);var zip=new java.util.zip.ZipOutputStream(Files.newOutputStream(root.resolve(name),StandardOpenOption.CREATE_NEW))){
                for(Path f:paths.filter(path->Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)).toList()){
                    String file=f.getFileName().toString();
                    if(!file.equals("config.yml")&&!file.endsWith(".properties"))continue;
                    zip.putNextEntry(new java.util.zip.ZipEntry(file));Files.copy(f,zip);zip.closeEntry();
                }
            }catch(IOException ex){getLogger().warning("Backup failed: "+ex);return;}
            getLogger().info("Saved "+name);
        });
        sender.sendMessage("Queued "+name);
    }
    public void onEnable(){
        saveDefaultConfig();
        for(String name:List.of("ru","en"))
            if(!new File(getDataFolder(),name+".properties").exists())saveResource(name+".properties",false);
        readSettings();
        getServer().getPluginManager().registerEvents(this,this);
        getServer().getPluginManager().registerEvents(monitor,this);
        getLogger().info("RiftCore DEV 18 | Jake_J2K | /rift help | "+mode+" | Java "+Runtime.version()+" | CPU "+cpu);
        Thread main=Thread.currentThread();
        heartbeat=System.nanoTime();
        watchdog=Executors.newSingleThreadScheduledExecutor();
        File folder=getDataFolder();
        workers.execute(()->diskMiB=folder.getUsableSpace()>>20);
        watchdog.scheduleWithFixedDelay(()->{
            if(System.nanoTime()-heartbeat>10_000_000_000L)
            {
                String dump=java.time.Instant.now()+" "+status+"\n"+Arrays.toString(main.getStackTrace());
                getLogger().warning("Tick watchdog "+dump);
                try {
                    Path target=folder.toPath().resolve("watchdog-"+((System.currentTimeMillis()/15000)%12)+".txt");
                    Files.writeString(target,dump);
                }catch(IOException ex){getLogger().warning(ex.toString());}
            }
        },15,15,TimeUnit.SECONDS);
        getServer().getScheduler().runTaskTimer(this,this::tick,20,20);
    }
    void tick(){
        heartbeat=System.nanoTime();
        double ms=getServer().getAverageTickTime();
        if(++ticks%30==0){
            File folder=getDataFolder();
            try{workers.execute(()->diskMiB=folder.getUsableSpace()>>20);}
            catch(RejectedExecutionException ignored){ /* Retry on next refresh. */ }
        }
        g.sample(ms);
        workers.setCorePoolSize(backgroundWorkers(mode));
        int chunks=0;
        var worlds=getServer().getWorlds();
        if(area!=null && !worlds.contains(area))stopGeneration("world unloaded");
        for(World world:worlds)chunks+=world.getChunkCount();
        try{generate();}catch(RuntimeException ex){stopGeneration(ex.toString());}
        long gc=ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(b->Math.max(0,b.getCollectionTime())).sum();
        Runtime rt=Runtime.getRuntime();
        status=String.format(Locale.ROOT,"RiftCore | %s %s | %s %d | TPS %.2f | MSPT %.2f | p95 %.2f | p99 %.2f | CPU cores %d | heap %d MiB | GC %d ms | disk %d MiB | %s %d | %s %d | %s %s | workers %s",
            t("profile"),mode,t("level"),g.level,getServer().getTPS()[0],ms,g.percentile(.95),g.percentile(.99),cpu,
            (rt.totalMemory()-rt.freeMemory())>>20,gc,diskMiB,
            t("players"),getServer().getOnlinePlayers().size(),t("chunks"),chunks,t("pause"),g.pause()||monitor.overloaded(),workers.getCorePoolSize());

        if(area!=null)status+=" | "+done+"/"+total+" ETA "+(done==0?"?":(System.nanoTime()-started)/1000000000L*(total-done)/done+"s");
        if(log.size()==600)log.remove(0);
        log.add(java.time.Instant.now()+" "+getRiftStatus());
        monitor.sample();
    }
    volatile long diskMiB=-1;
    int ticks;
    int backgroundWorkers(Mode profile){
        int desired=switch(profile){
            case VANILLA,AUTO -> g.workers(cpu);
            case QUALITY -> 4;
            case BALANCED -> 3;
            case PERFORMANCE -> 2;
            case EXTREME -> 1;
            case CUSTOM -> Math.clamp(settings.getInt("background-workers",2),1,4);
        };
        return Math.min(desired,Math.max(1,cpu-1));
    }
    void stopGeneration(String reason){
        getLogger().warning("Pregen stopped at "+done+": "+reason);
        area=null;
        pending=null;
    }
    void generate(){
        if(area==null)return;
        if(pending!=null){
            if(!pending.isDone())return;
            if(pending.isCompletedExceptionally()||pending.getNow(null)==null){
                getLogger().warning("Pregen stopped at "+done);area=null;pending=null;return;
            }
            pending=null;
            if(++done>=total){area=null;getLogger().info("Pregen OK");return;}
        }
        if(!g.pause() && !monitor.overloaded())
            pending=area.getChunkAtAsync(x+done%(2*r+1)-r,z+done/(2*r+1)-r,true);
    }
    void profile(Mode m){
        saveSetting("profile",m.name());
        mode=m;
    }
    void saveSetting(String key,String value){
        var previous=settings.get(key);
        settings.set(key,value);
        try{
            var root=getDataFolder().toPath();
            var temp=Files.createTempFile(root,"profile-",".tmp");
            try {
                settings.save(temp.toFile());
                Files.move(temp,root.resolve("config.yml"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            }finally{Files.deleteIfExists(temp);}
        }catch(IOException ex){settings.set(key,previous);throw new IllegalStateException(ex);}
    }
    private void regionReport(CommandSender sender,String arg){
        boolean start=arg.equalsIgnoreCase("start");
        if(!start && !arg.matches("[1-9][0-9]{0,5}")){sender.sendMessage("/rift regions start | 1 ...");return;}
        int page=start?1:Integer.parseInt(arg);
        boolean found=false;
        try{
            for(World world:getServer().getWorlds()){
                Object handle=world.getClass().getMethod("getHandle").invoke(world);
                for(String method:List.of("getBlockTicks","getFluidTicks")){
                    Object queue=handle.getClass().getMethod(method).invoke(handle);
                    if(start){queue.getClass().getMethod("riftCapture").invoke(queue);continue;}
                    var lines=(List<?>)queue.getClass().getMethod("riftRegions",int.class).invoke(queue,page);
                    if(lines.isEmpty())continue;
                    found=true;
                    sender.sendMessage("◆ "+world.getName()+" • "+(method.equals("getBlockTicks")?Ui.text("World","Мир"):Ui.text("Fluids","Жидкости")));
                    for(Object line:lines)sender.sendMessage(line.toString());
                }
            }
            if(start)sender.sendMessage(Ui.text("Recording for 30 seconds. View with /rift regions 1","Запись на 30 секунд. Результат — /rift regions 1"));
            else if(!found)sender.sendMessage(Ui.text("No samples yet. Use /rift regions start","Нет данных. Запустите /rift regions start"));
            else sender.sendMessage(Ui.text("Coordinates in 512-block regions. Nested times overlap.","Координаты регионов по 512 блоков. Вложенное время пересекается."));
        }catch(ReflectiveOperationException ex){sender.sendMessage(Ui.text("Requires RiftCore DEV 18","Нужен сервер RiftCore DEV 18"));}
    }

    @Override public List<String> onTabComplete(CommandSender s,Command c,String label,String[] a){
        if(!s.hasPermission("rift.admin") || a.length==0)return List.of();
        List<String> choices=a.length==1?Guide.keys:
            a.length!=2?List.of():switch(a[0].toLowerCase(Locale.ROOT)){
                case "help"->Guide.topics();
                case "language","lang"->List.of("en","ru");
                case "regions"->List.of("start","1","2","3");
                case "benchmark"->List.of("start","stop");
                case "profile"->Arrays.stream(Mode.values()).map(Enum::name).toList();

                case "pregen"->java.util.stream.Stream.concat(java.util.stream.Stream.of("stop"),getServer().getWorlds().stream().map(World::getName)).toList();
                default->List.of();
            };
        return choices.stream().filter(x->x.regionMatches(true,0,a[a.length-1],0,a[a.length-1].length())).toList();
    }
    public boolean onCommand(CommandSender s,Command c,String label,String[] a){
        if(!s.hasPermission("rift.admin"))return true;
        try{
            switch(a.length==0?"help":a[0].toLowerCase(Locale.ROOT)){
                case "language","lang"->{
                    if(a.length==2 && (a[1].equalsIgnoreCase("en")||a[1].equalsIgnoreCase("ru"))){
                        String next=a[1].toLowerCase(Locale.ROOT);
                        var translations=new Properties();
                        for(String file:List.of("en",next)){
                            try(var in=Files.newBufferedReader(getDataFolder().toPath().resolve(file+".properties"))){translations.load(in);}
                            catch(IOException ex){throw new IllegalStateException(ex);}
                        }
                        saveSetting("language",next);
                        lang.clear();lang.putAll(translations);Ui.select(next);
                        Guide.show(s,new String[0]);
                    }else{
                        s.sendMessage(net.kyori.adventure.text.Component.text("◆ "+Ui.code().toUpperCase(Locale.ROOT)+"   ")
                            .append(net.kyori.adventure.text.Component.text("[ English ]",net.kyori.adventure.text.format.NamedTextColor.AQUA)
                                .clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand("/rift language en")))
                            .append(net.kyori.adventure.text.Component.text("   [ Русский ]",net.kyori.adventure.text.format.NamedTextColor.LIGHT_PURPLE)
                                .clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand("/rift language ru"))));
                        s.sendMessage(Ui.text("Server-wide • /rift language en | ru","Для всех администраторов • /rift language en | ru"));
                    }
                }
                case "advice"->monitor.advice(s);
                case "reload"->{
                    Hints old=hints;
                    readSettings();
                    if(old!=hints) for(Player player:getServer().getOnlinePlayers())player.updateCommands();
                    s.sendMessage("RiftCore OK | "+mode+" | command-hints="+hints);
                }
                case "hints"->s.sendMessage("command-hints="+hints+Ui.text(" | CLEAN hides prefixes, OFF hides suggestions, PAPER follows Paper. config.yml → /rift reload"," | CLEAN — без префиксов, OFF — без подсказок, PAPER — настройки Paper. config.yml → /rift reload"));
                case "backup"->backup(s);
                case "benchmark","spikes","farms","heatmap","plugins","worlds","network","memory","history"->{
                    a[0]=a[0].toLowerCase(Locale.ROOT);monitor.command(s,a);
                }
                case "status","tps"->Guide.dashboard(s,this);
                case "version"->s.sendMessage("RiftCore DEV 18 | Minecraft 26.4.1 | Jake_J2K");
                case "regions"->{
                    if(a.length>1){regionReport(s,a[1]);break;}
                    Guide.explainRegions(s);
                    s.sendMessage(Ui.text("Measure 30 s  /rift regions start    Results  /rift regions 1","Замер 30 с  /rift regions start    Результат  /rift regions 1"));
                    int threads=Math.clamp(Integer.getInteger("rift.regionThreads",cpu/4),0,8);
                    s.sendMessage("RiftCore | region queue workers="+(threads<2?0:threads)+" | threshold="+Math.max(4096,Integer.getInteger("rift.regionThreshold",16384))+" | simulation=main");
                    for(String type:List.of("ticks.LevelTicks","level.pathfinder.PathFinder","entity.ai.sensing.Sensor")){
                        try{
                            var api=Class.forName("net.minecraft.world."+type);
                            s.sendMessage(String.valueOf(api.getMethod("riftStats").invoke(null)));
                        }catch(ReflectiveOperationException ignored){ /* standalone Paper has no counters */ }
                    }
                }
                case "doctor"->{
                    Guide.dashboard(s,this);
                    Guide.services(s);
                    for(World w:getServer().getWorlds())s.sendMessage(w.getName()+" | view="+w.getViewDistance()+" simulation="+w.getSimulationDistance()+" chunks="+w.getChunkCount());
                }
                case "profile"-> {if(a.length>1)profile(Mode.valueOf(a[1].toUpperCase(Locale.ROOT)));s.sendMessage(mode.name()+Ui.text(" • Background workers • "," • Фоновые потоки: ")+backgroundWorkers(mode)+Ui.text(" • World distances unchanged"," • Дистанции мира сохранены"));}
                case "experiment"->s.sendMessage(Ui.text("Distance changes are disabled. Profiles only manage background jobs.","Изменение дальности отключено. Профили управляют только фоновыми задачами."));
                case "pregen"->{
                    if(a.length<2){s.sendMessage(area==null?"/rift pregen <world> <1..128>":area.getName()+" "+done+"/"+total);break;}
                    if(a[1].equals("stop")){area=null;pending=null;s.sendMessage("STOP");break;}
                    if(a.length!=3){s.sendMessage("/rift pregen <world> <1..128>");break;} if(area!=null){s.sendMessage("/rift pregen stop");break;}
                    World w=Objects.requireNonNull(getServer().getWorld(a[1]));
                    int radius=Integer.parseInt(a[2]);
                    if(radius<1||radius>128)throw new IllegalArgumentException();
                    x=w.getSpawnLocation().getBlockX()>>4;z=w.getSpawnLocation().getBlockZ()>>4;
                    r=radius;done=0;total=(2*r+1)*(2*r+1);started=System.nanoTime();area=w;
                    s.sendMessage("Pregen "+total);
                }
                case "report"->{
                    var snapshot=List.copyOf(log);
                    Path file=getDataFolder().toPath().resolve("report-"+UUID.randomUUID()+".txt");
                    workers.execute(()->{try{Files.write(file,snapshot,StandardOpenOption.CREATE_NEW);}catch(IOException e){getLogger().warning(e.toString());}});
                    s.sendMessage("Queued "+file);
                }
                case "menu"->{
                    if(!(s instanceof Player p)){s.sendMessage("Menu is available in game. /rift profile "+Arrays.toString(Mode.values()));return true;}
                    Inventory inv=getServer().createInventory(null,9,"RiftCore | "+t("profile"));
                    for(Mode m:Mode.values()){
                        ItemStack item=new ItemStack(m==mode?Material.EMERALD:Material.PAPER);
                        var meta=item.getItemMeta();
                        meta.displayName(net.kyori.adventure.text.Component.text((m==mode?"✓ ":"")+m.name(),
                            m==mode?net.kyori.adventure.text.format.NamedTextColor.GREEN:net.kyori.adventure.text.format.NamedTextColor.AQUA));
                        meta.lore(List.of(net.kyori.adventure.text.Component.text(Ui.text("Background workers • ","Фоновые потоки • ")+backgroundWorkers(m)),
                            net.kyori.adventure.text.Component.text(Ui.text("World distances unchanged","Дистанции мира сохраняются")),
                            net.kyori.adventure.text.Component.text(m==mode?Ui.text("Selected","Сейчас выбран"):Ui.text("Click to select","Нажмите для выбора"))));
                        item.setItemMeta(meta);
                        inv.setItem(m.ordinal(),item);
                    }
                    p.openInventory(inv);menus.put(p.getUniqueId(),inv);
                }
                case "help"->Guide.show(s,a); default->{s.sendMessage(Ui.text("Unknown command. Choose a section or enter /rift help <command>.","Команда не найдена. Выберите раздел или введите /rift help <команда>."));Guide.show(s,new String[0]);}
            }
        }catch(RuntimeException e){s.sendMessage(t("error"));if(a.length>0)Guide.detail(s,a[0]);getLogger().warning(e.toString());}
        return true;
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void commands(org.bukkit.event.player.PlayerCommandSendEvent event){
        Hints policy=hints;
        boolean admin=event.getPlayer().hasPermission("rift.admin");
        event.getCommands().removeIf(label->{
            if(policy==Hints.OFF || policy==Hints.CLEAN && label.indexOf(':')>=0)return true;
            String key=label.substring(label.lastIndexOf(':')+1);
            return !admin && (key.equalsIgnoreCase("rift")||key.equalsIgnoreCase("riftcore"));
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void suggestions(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent event){
        Hints policy=hints;
        if(policy==Hints.OFF){event.setCancelled(true);return;}
        if(policy!=Hints.CLEAN)return;
        String input=event.getBuffer();
        // Keep resource identifiers and other arguments intact, including custom plugin completions.
        if(input.indexOf(' ')>=0 || input.indexOf('\t')>=0)return;
        var original=event.getSuggestions();
        var visible=original.getList().stream().filter(entry->
            entry.getText().indexOf(':')<0 && input.indexOf(':')<0).toList();
        if(visible.isEmpty())event.setCancelled(true);
        else if(visible.size()!=original.getList().size())event.setSuggestions(
            new com.mojang.brigadier.suggestion.Suggestions(original.getRange(),new ArrayList<>(visible)));
    }
    @EventHandler public void click(InventoryClickEvent e){
        UUID id=e.getWhoClicked().getUniqueId();
        if(!e.getInventory().equals(menus.get(id)))return;
        e.setCancelled(true);
        int slot=e.getRawSlot();
        if(slot>=0 && slot<Mode.values().length && e.getWhoClicked().hasPermission("rift.admin")){
            profile(Mode.values()[slot]);e.getWhoClicked().sendMessage(mode.name());
        }
    }
    @EventHandler public void drag(InventoryDragEvent e){
        if(e.getInventory().equals(menus.get(e.getWhoClicked().getUniqueId())))e.setCancelled(true);
    }
    @EventHandler public void close(InventoryCloseEvent e){menus.remove(e.getPlayer().getUniqueId());}
    public void onDisable(){
        if(watchdog!=null)watchdog.shutdownNow();
        if(panel!=null)panel.close();
        monitor.close();
        workers.shutdown();
        area=null;pending=null;

        for(Player p:getServer().getOnlinePlayers())if(menus.containsKey(p.getUniqueId()))p.closeInventory();
    }
}

