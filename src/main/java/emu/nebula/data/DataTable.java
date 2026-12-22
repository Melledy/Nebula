package emu.nebula.data;

import java.util.Iterator;
import java.util.stream.Stream;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectSet;

public class DataTable<T> implements Iterable<T> {
    private Int2ObjectMap<T> map;
    
    public DataTable() {
        this.map = new Int2ObjectOpenHashMap<>();
    }
    
    @SuppressWarnings("unchecked")
    public void add(Object res) {
        if (res instanceof BaseDef r) {
            int key = r.getId();
            
            if (r.hasSecondaryKey()) {
                key = (key << 16) + r.getSecondaryId();
            }
            
            this.map.put(key, (T) res);
        }
    }
    
    public boolean contains(int id) {
        return this.map.containsKey(id);
    }
    
    public int size() {
        return this.map.size();
    }
    
    // Wrapper functions
    
    /**
     * Wrapper for {@link it.unimi.dsi.fastutil.ints.Int2ObjectMap.get}
     */
    public T get(int id) {
        return this.map.get(id);
    }
    
    public T get(int id, int secondaryId) {
        return this.map.get((id << 16) + secondaryId);
    }

    /**
     * Wrapper for {@link it.unimi.dsi.fastutil.ints.Int2ObjectMap.containsKey}
     */
    public boolean containsKey(int id) {
        return this.map.containsKey(id);
    }

    /**
     * Wrapper for {@link it.unimi.dsi.fastutil.ints.Int2ObjectMap.keySet}
     */
    public IntSet keySet() {
        return this.map.keySet();
    }

    /**
     * Wrapper for {@link it.unimi.dsi.fastutil.ints.Int2ObjectMap.values}
     */
    public ObjectCollection<T> values() {
        return this.map.values();
    }

    /**
     * Wrapper for {@link it.unimi.dsi.fastutil.ints.Int2ObjectMap.int2ObjectEntrySet}
     */
    public ObjectSet<Int2ObjectMap.Entry<T>> int2ObjectEntrySet() {
        return this.map.int2ObjectEntrySet();
    }
    
    // Iterable/Streamable
    
    @Override
    public Iterator<T> iterator() {
        return this.values().iterator();
    }
    
    public Stream<T> stream() {
        return this.values().stream();
    }
    
    // Custom
    
    public IntCollection getIds() {
        return this.map.keySet();
    }
    
    public IntCollection getAllIds() {
        return this.getIds();
    }

}
