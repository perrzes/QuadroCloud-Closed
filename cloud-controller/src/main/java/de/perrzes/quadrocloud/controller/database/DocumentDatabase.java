package de.perrzes.quadrocloud.controller.database;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.h2.mvstore.MVMap;
import org.h2.mvstore.MVStore;

@Singleton
public final class DocumentDatabase {
    public static final int MAX_VALUE_BYTES = 1024 * 1024;

    private static final Pattern COLLECTION = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_:-][A-Za-z0-9_.:-]{0,127}");

    private final MVStore store;

    @Inject
    DocumentDatabase(@HomeDirectory Path home) throws IOException {
        Path file = home.resolve("data").resolve("database.mv");
        Files.createDirectories(file.getParent());
        this.store = new MVStore.Builder().fileName(file.toString()).open();
    }

    public synchronized Optional<String> get(String collection, String key) {
        return Optional.ofNullable(map(collection).get(check(KEY, key)));
    }

    public synchronized void put(String collection, String key, String value) {
        map(collection).put(check(KEY, key), value);
        store.commit();
    }

    public synchronized void delete(String collection, String key) {
        map(collection).remove(check(KEY, key));
        store.commit();
    }

    public synchronized long add(String collection, String key, long amount) {
        long current = Long.parseLong(get(collection, key).orElse("0"));
        long result = Math.addExact(current, amount);
        put(collection, key, Long.toString(result));
        return result;
    }

    public synchronized List<String> keys(String collection) {
        return new ArrayList<>(map(collection).keySet());
    }

    public synchronized void close() {
        if (!store.isClosed()) {
            store.close();
        }
    }

    private MVMap<String, String> map(String collection) {
        return store.openMap(check(COLLECTION, collection));
    }

    private static String check(Pattern pattern, String value) {
        if (!pattern.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid name: " + value);
        }
        return value;
    }
}
