package com.arthur.vecna.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Converts float[] <-> String so Hibernate can read/write the vector(384) column
// without using getArray(), which fails because `vector` is not a native PostgreSQL array.
@Converter
public class FloatArrayVectorConverter implements AttributeConverter<float[], String> {

    @Override
    public String convertToDatabaseColumn(float[] attribute) {
        if (attribute == null) return null;
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < attribute.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(attribute[i]);
        }
        return sb.append("]").toString();
    }

    @Override
    public float[] convertToEntityAttribute(String dbData) {
        if (dbData == null) return null;
        String[] parts = dbData.substring(1, dbData.length() - 1).split(",");
        float[] result = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = Float.parseFloat(parts[i].trim());
        }
        return result;
    }
}
