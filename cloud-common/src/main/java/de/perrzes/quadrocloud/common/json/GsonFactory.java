package de.perrzes.quadrocloud.common.json;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;

public final class GsonFactory {
    private GsonFactory() {}

    public static Gson create() {
        return new GsonBuilder()
                .disableHtmlEscaping()
                .registerTypeAdapterFactory(new LenientEnumFactory())
                .create();
    }

    private static final class LenientEnumFactory implements TypeAdapterFactory {
        @Override
        @SuppressWarnings("unchecked")
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            Class<? super T> raw = type.getRawType();
            if (!raw.isEnum()) {
                return null;
            }
            Object[] constants = raw.getEnumConstants();
            return new TypeAdapter<T>() {
                @Override
                public void write(JsonWriter out, T value) throws IOException {
                    out.value(((Enum<?>) value).name().toLowerCase(Locale.ROOT));
                }

                @Override
                public T read(JsonReader in) throws IOException {
                    String text = in.nextString();
                    for (Object constant : constants) {
                        if (((Enum<?>) constant).name().equalsIgnoreCase(text)) {
                            return (T) constant;
                        }
                    }
                    throw new JsonParseException(
                            "Unknown value '"
                                    + text
                                    + "', expected one of "
                                    + Arrays.toString(constants).toLowerCase(Locale.ROOT));
                }
            }.nullSafe();
        }
    }
}
