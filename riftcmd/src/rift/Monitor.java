package rift;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.world.*;

import org.bukkit.plugin.Plugin;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.lang.management.ManagementFactory;
import java.sql.*;
import java.time.Instant;

final class Monitor implements Listener {
    private final Rift owner;
    private final double[] window=new double[1200];
    private final ArrayDeque<String> spikes=new ArrayDeque<>();
    private final Map<String,it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Cell>> cells=new HashMap<>();
    private int cellCount,retracts;
    private long untracked;
    private Cell recent;
    private record FarmReport(String summary,List<String> lines){}
    private volatile FarmReport farmReport=new FarmReport(Ui.text("Collecting the first 200 ticks","Собираю данные за первые 200 тиков"),List.of());
    private final ArrayDeque<Row> batch=new ArrayDeque<>();
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8),r->{Thread t=new Thread(r,"RiftCore metrics");t.setDaemon(true);return t;});
    private int recovery;
    boolean overloaded(){return recovery>0;}
    private int index,size,loads,newChunks,unloads,pistons,signals,spawns,seconds;
    private double[] trial;
    private int trialIndex;
    private long started;
    private volatile String benchmark="No completed sample";
    private volatile String summary="Warming up";
    private volatile String storage="waiting";
    private volatile List<String> hotspots=List.of();
    private static final class Cell {
        final String world;
        final int x,z;
        int signals,extensions,returns,spawns;
        Cell(String w,int x,int z){world=w;this.x=x;this.z=z;}
        int total(){return signals+extensions+returns+spawns;}
        String describe(){return world+"  ["+x+", "+z+Ui.text("]  •  signals ","]  •  сигналов ")+signals+Ui.text("  •  pistons ","  •  поршни ")+extensions+"↑ "+returns+Ui.text("↓  •  spawns ","↓  •  спавн ")+spawns;}
    }
    private record Row(long time,String line){}
    Monitor(Rift owner){this.owner=owner;}
    private Cell cell(World world,int blockX,int blockZ){
        int x=blockX>>4,z=blockZ>>4;
        String name=world.getName();
        if(recent!=null && recent.x==x && recent.z==z && recent.world.equals(name))return recent;
        long key=((long)x<<32)|(z&0xffffffffL);
        var map=cells.get(name);
        Cell value=map==null?null:map.get(key);
        if(value==null){
            // Only the diagnostic detail is bounded. Never alter the event.
            if(cellCount>=4096){untracked++;return null;}
            if(map==null){
                map=new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
                cells.put(name,map);
            }
            value=new Cell(name,x,z);
            map.put(key,value);
            cellCount++;
        }
        return recent=value;
    }
    private Cell cell(org.bukkit.block.Block b){return cell(b.getWorld(),b.getX(),b.getZ());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void redstone(BlockRedstoneEvent e){signals++;var c=cell(e.getBlock());if(c!=null)c.signals++;}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void piston(BlockPistonExtendEvent e){pistons++;var c=cell(e.getBlock());if(c!=null)c.extensions++;}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void retract(BlockPistonRetractEvent e){retracts++;var c=cell(e.getBlock());if(c!=null)c.returns++;}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void spawn(CreatureSpawnEvent e){
        spawns++;var pos=e.getLocation();
        var c=cell(e.getEntity().getWorld(),pos.getBlockX(),pos.getBlockZ());
        if(c!=null)c.spawns++;
    }
    @EventHandler public void load(ChunkLoadEvent e){loads++;if(e.isNewChunk())newChunks++;}
    @EventHandler public void unload(ChunkUnloadEvent e){unloads++;}
    @EventHandler public void end(ServerTickEndEvent e){
        double ms=e.getTickDuration();
        window[index++]=ms;
        if(index==window.length)index=0;
        if(size<window.length)size++;
        if(recovery>0)recovery--;
        if(ms>50){
            recovery=60;
            if(spikes.size()==64)spikes.removeFirst();
            spikes.addLast(Instant.now()+" tick="+e.getTickNumber()+" "+Math.round(ms*100)/100.0+" ms players="+Bukkit.getOnlinePlayers().size());
        }
        if(trial!=null){
            trial[trialIndex++]=ms;
            if(trialIndex==trial.length){
                double[] data=trial;trial=null;
                double tps=data.length*1e9/(System.nanoTime()-started);
                benchmark=stats(data)+String.format(Locale.ROOT," TPS %.2f",tps);
                owner.getLogger().info("Benchmark "+benchmark);
            }
        }
    }
    private static String stats(double[] data){
        if(data.length==0)return "Warming up";
        Arrays.sort(data);
        return String.format(Locale.ROOT,"ticks %d mean %.2f p95 %.2f p99 %.2f max %.2f ms >50ms %d",
            data.length,Arrays.stream(data).average().orElse(0),data[(int)Math.ceil(data.length*.95)-1],
            data[(int)Math.ceil(data.length*.99)-1],data[data.length-1],Arrays.stream(data).filter(x->x>50).count());
    }
    void sample(){
        seconds++;
        if(seconds%10==0){
            // Hand off the maps, not live World or Block references.
            var copy=new HashMap<>(cells);
            cells.clear();recent=null;
            String farms=Ui.text("200 ticks  •  Redstone ","200 тиков  •  Редстоун ")+signals+Ui.text("  •  Pistons ","  •  Поршни ")+pistons+"↑ "+retracts+Ui.text("↓  •  Spawns ","↓  •  Спавн ")+spawns
                +Ui.text("  •  Chunks ","  •  Чанки ")+cellCount+(untracked==0?"":Ui.text("  •  Without detail ","  •  Без детализации ")+untracked);
            String counts=farms+" | chunks loaded/new/unloaded="+loads+"/"+newChunks+"/"+unloads;
            signals=pistons=retracts=spawns=loads=newChunks=unloads=cellCount=0;
            untracked=0;
            double[] data=Arrays.copyOf(window,size);
            submit(()->{
                summary=stats(data)+" | "+counts;
                var top=new PriorityQueue<Cell>(Comparator.comparingInt(Cell::total));
                for(var map:copy.values())for(Cell c:map.values()){
                    if(top.size()<10)top.add(c);
                    else if(c.total()>top.peek().total()){top.poll();top.add(c);}
                }
                hotspots=top.stream().sorted(Comparator.comparingInt(Cell::total).reversed()).map(Cell::describe).toList();
                farmReport=new FarmReport(farms,hotspots);
            });
        }
        if(batch.size()==600)batch.removeFirst();
        batch.add(new Row(System.currentTimeMillis(),owner.status));
        if(batch.size()>=30 && (!overloaded()||batch.size()>=300))flush();
    }
    private void submit(Runnable job){
        try{io.execute(job);}catch(RejectedExecutionException ex){storage="I/O queue full";}
    }
    private void flush(){
        if(batch.isEmpty()||io.getQueue().remainingCapacity()==0)return;
        var rows=List.copyOf(batch);batch.clear();
        Path db=owner.getDataFolder().toPath().resolve("metrics.sqlite");
        submit(()->{
            try(var c=DriverManager.getConnection("jdbc:sqlite:"+db.toAbsolutePath());
                var st=c.createStatement()){
                st.executeUpdate("CREATE TABLE IF NOT EXISTS samples (at_ms INTEGER PRIMARY KEY, metrics TEXT NOT NULL)");
                c.setAutoCommit(false);
                try(var p=c.prepareStatement("INSERT OR REPLACE INTO samples VALUES(?,?)")){
                    for(Row r:rows){p.setLong(1,r.time);p.setString(2,r.line);p.addBatch();}
                    p.executeBatch();
                }
                st.executeUpdate("DELETE FROM samples WHERE at_ms < "+(System.currentTimeMillis()-604800000L));
                c.commit();storage="SQLite OK";
            }catch(Exception e){storage="SQLite: "+e.getMessage();owner.getLogger().warning(storage);}
        });
    }
    String details(){return summary+" | "+storage;}
    void close(){
        flush();io.shutdown();
        try{if(!io.awaitTermination(3,TimeUnit.SECONDS))owner.getLogger().warning("Pending metrics");}
        catch(InterruptedException ex){Thread.currentThread().interrupt();}
    }
    void advice(CommandSender sender){
        if(size<20){sender.sendMessage(Ui.text("Wait for 20 ticks.","Дождитесь 20 тиков."));return;}
        double[] ticks=Arrays.copyOf(window,size);
        Arrays.sort(ticks);
        long slow=Arrays.stream(ticks).filter(v->v>50).count();
        double p99=ticks[(int)Math.ceil(size*.99)-1];
        sender.sendMessage(String.format(Locale.ROOT,"◆  p99 %.2f ms    >50ms %d/%d",p99,slow,size));
        if(slow>0)sender.sendMessage(Ui.text("Slow ticks detected. Capture 30 s with /rift regions start, then compare /rift regions 1 and /rift spikes.",
            "Есть долгие тики. Запустите /rift regions start и через 30 с сравните /rift regions 1 и /rift spikes."));
        else sender.sendMessage(Ui.text("No ticks over 50 ms in this window. For latency see /rift network.",
            "В этом окне нет тиков дольше 50 мс. Задержка игроков — /rift network."));
        if(loads>0 && newChunks>50)sender.sendMessage(Ui.text("Many new chunks. Consider /rift help pregen outside peak hours.",
            "Много новых чанков. Рассмотрите /rift help pregen вне пиковых часов."));
        if(signals+pistons+retracts>500)sender.sendMessage(Ui.text("Frequent block events. Locate active chunks with /rift farms before profiling.",
            "Частые обновления механизмов. Перед профилированием посмотрите /rift farms."));
        Runtime rt=Runtime.getRuntime();
        if(rt.totalMemory()-rt.freeMemory()>rt.maxMemory()*.85)sender.sendMessage(Ui.text("Heap above 85%. Check /rift memory and GC logs.",
            "Занято более 85% кучи. Посмотрите /rift memory и журнал GC."));
    }
    void command(CommandSender s,String[] args){
        switch(args[0]){
            case "benchmark" -> {
                if(args.length==1){s.sendMessage(trial==null?benchmark+" /rift benchmark start [seconds]":trialIndex+"/"+trial.length);return;}
                if(args[1].equals("stop")){trial=null;s.sendMessage("STOP");return;}
                int n=args.length>2?Integer.parseInt(args[2]):60;
                if(!args[1].equals("start")||n<5||n>600||trial!=null){s.sendMessage("/rift benchmark start 5..600 | stop");return;}
                trial=new double[n*20];trialIndex=0;started=System.nanoTime();s.sendMessage("Benchmark "+trial.length+" ticks");
            }
            case "spikes" -> {s.sendMessage(stats(Arrays.copyOf(window,size)));spikes.stream().skip(Math.max(0,spikes.size()-8)).forEach(s::sendMessage);}
            case "farms" -> {
                s.sendMessage(net.kyori.adventure.text.Component.text(Ui.text("◆  Farms and mobs","◆  Механизмы и мобы"),net.kyori.adventure.text.format.NamedTextColor.AQUA));
                var report=farmReport;
                s.sendMessage(report.summary());
                report.lines().stream().limit(5).forEach(s::sendMessage);
                s.sendMessage(Ui.text("↑ extend   ↓ retract   •   Brackets show chunk coordinates","↑ выдвижение   ↓ возврат   •   В скобках координаты чанка"));
                s.sendMessage(Ui.text("Event counts measure activity, not CPU time.","События показывают активность, а не время работы фермы."));
            }
            case "heatmap" -> {s.sendMessage(summary);hotspots.forEach(s::sendMessage);}
            case "plugins" -> {
                for(Plugin p:Bukkit.getPluginManager().getPlugins())s.sendMessage(p.getName()+" "+p.getPluginMeta().getVersion()+" "+(p.isEnabled()?"ON":"OFF"));
                for(World w:Bukkit.getWorlds())w.getPluginChunkTickets().forEach((p,c)->s.sendMessage(w.getName()+" "+p.getName()+" tickets="+c.size()));
            }
            case "worlds" -> {
                for(World w:Bukkit.getWorlds())s.sendMessage(w.getName()+" players="+w.getPlayers().size()+" entities="+w.getEntityCount()+" blockEntities="+w.getTileEntityCount()+" ticking="+w.getTickableTileEntityCount()+" chunks="+w.getChunkCount());
            }
            case "network" -> {
                int[] ping=Bukkit.getOnlinePlayers().stream().mapToInt(p->p.getPing()).sorted().toArray();
                s.sendMessage("players="+ping.length+(ping.length==0?"":" ping median="+ping[ping.length/2]+" p95="+ping[(int)Math.ceil(.95*ping.length)-1]+" ms"));
            }
            case "memory" -> {
                var heap=ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
                s.sendMessage("heap MiB "+(heap.getUsed()>>20)+"/"+(heap.getMax()>>20)+" threads="+ManagementFactory.getThreadMXBean().getThreadCount()+" queued="+io.getQueue().size()+" "+storage);
                for(var gc:ManagementFactory.getGarbageCollectorMXBeans())s.sendMessage(gc.getName()+" count="+gc.getCollectionCount()+" time="+gc.getCollectionTime()+" ms");
            }
            case "history" -> {s.sendMessage(details());owner.log.stream().skip(Math.max(0,owner.log.size()-3)).forEach(s::sendMessage);}
        }
    }
}
