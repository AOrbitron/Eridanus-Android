package com.eridanus.assistant.net

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

/**
 * Shared lenient Gson instance.
 * Python backends (e.g. time.time()) frequently serialize epoch timestamps as JSON floats
 * like `1798570773.326877` or numeric strings; standard Gson throws NumberFormatException
 * when mapping those into Kotlin Long/Int fields.
 */
object EridanusGson {

    private class LenientLongAdapter(private val primitive: Boolean) : TypeAdapter<Long?>() {
        override fun write(out: JsonWriter, value: Long?) {
            if (value == null) out.nullValue() else out.value(value)
        }

        override fun read(reader: JsonReader): Long? {
            return when (reader.peek()) {
                JsonToken.NULL -> {
                    reader.nextNull()
                    if (primitive) 0L else null
                }
                JsonToken.NUMBER -> {
                    val raw = reader.nextString()
                    raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong() ?: if (primitive) 0L else null
                }
                JsonToken.STRING -> {
                    val raw = reader.nextString().trim()
                    if (raw.isEmpty()) {
                        if (primitive) 0L else null
                    } else {
                        raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong() ?: if (primitive) 0L else null
                    }
                }
                JsonToken.BOOLEAN -> if (reader.nextBoolean()) 1L else 0L
                else -> {
                    reader.skipValue()
                    if (primitive) 0L else null
                }
            }
        }
    }

    private class LenientIntAdapter(private val primitive: Boolean) : TypeAdapter<Int?>() {
        override fun write(out: JsonWriter, value: Int?) {
            if (value == null) out.nullValue() else out.value(value)
        }

        override fun read(reader: JsonReader): Int? {
            return when (reader.peek()) {
                JsonToken.NULL -> {
                    reader.nextNull()
                    if (primitive) 0 else null
                }
                JsonToken.NUMBER -> {
                    val raw = reader.nextString()
                    raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt() ?: if (primitive) 0 else null
                }
                JsonToken.STRING -> {
                    val raw = reader.nextString().trim()
                    if (raw.isEmpty()) {
                        if (primitive) 0 else null
                    } else {
                        raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt() ?: if (primitive) 0 else null
                    }
                }
                JsonToken.BOOLEAN -> if (reader.nextBoolean()) 1 else 0
                else -> {
                    reader.skipValue()
                    if (primitive) 0 else null
                }
            }
        }
    }

    private class LenientDoubleAdapter(private val primitive: Boolean) : TypeAdapter<Double?>() {
        override fun write(out: JsonWriter, value: Double?) {
            if (value == null) out.nullValue() else out.value(value)
        }

        override fun read(reader: JsonReader): Double? {
            return when (reader.peek()) {
                JsonToken.NULL -> {
                    reader.nextNull()
                    if (primitive) 0.0 else null
                }
                JsonToken.NUMBER -> reader.nextDouble()
                JsonToken.STRING -> {
                    val raw = reader.nextString().trim()
                    raw.toDoubleOrNull() ?: if (primitive) 0.0 else null
                }
                JsonToken.BOOLEAN -> if (reader.nextBoolean()) 1.0 else 0.0
                else -> {
                    reader.skipValue()
                    if (primitive) 0.0 else null
                }
            }
        }
    }

    val instance: Gson = GsonBuilder()
        .setLenient()
        .registerTypeAdapter(Long::class.javaPrimitiveType, LenientLongAdapter(primitive = true))
        .registerTypeAdapter(java.lang.Long::class.java, LenientLongAdapter(primitive = false))
        .registerTypeAdapter(Int::class.javaPrimitiveType, LenientIntAdapter(primitive = true))
        .registerTypeAdapter(java.lang.Integer::class.java, LenientIntAdapter(primitive = false))
        .registerTypeAdapter(Double::class.javaPrimitiveType, LenientDoubleAdapter(primitive = true))
        .registerTypeAdapter(java.lang.Double::class.java, LenientDoubleAdapter(primitive = false))
        .create()
}
