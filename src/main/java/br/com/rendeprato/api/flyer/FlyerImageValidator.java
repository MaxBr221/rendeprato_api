package br.com.rendeprato.api.flyer;

import br.com.rendeprato.api.common.BusinessRuleException;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Valida tipo MIME, tamanho maximo e assinatura binaria (magic bytes) de imagens de encarte.
 */
@Component
public class FlyerImageValidator {

    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    public ValidatedFlyerImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Envie uma imagem de encarte nao vazia.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessRuleException("A imagem do encarte excede o limite maximo de 5 MB.");
        }

        String normalizedMime = normalizeMimeType(file.getContentType());
        if (normalizedMime == null || !ALLOWED_MIME_TYPES.contains(normalizedMime)) {
            throw new BusinessRuleException("Formato de imagem nao suportado. Envie JPEG, PNG ou WebP.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessRuleException("Nao foi possivel ler os bytes da imagem enviada.");
        }

        if (bytes.length == 0 || bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new BusinessRuleException("Tamanho da imagem do encarte fora do permitido (1 byte a 5 MB).");
        }
        if (!matchesMagicBytes(bytes, normalizedMime)) {
            throw new BusinessRuleException("O conteudo do arquivo nao corresponde a uma imagem JPEG, PNG ou WebP valida.");
        }

        return new ValidatedFlyerImage(bytes, normalizedMime);
    }

    private String normalizeMimeType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        String baseType = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if ("image/jpg".equals(baseType)) {
            return "image/jpeg";
        }
        return baseType;
    }

    private boolean matchesMagicBytes(byte[] bytes, String mimeType) {
        return switch (mimeType) {
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P'
                    && bytes[2] == 'N'
                    && bytes[3] == 'G'
                    && (bytes[4] & 0xFF) == 0x0D
                    && (bytes[5] & 0xFF) == 0x0A
                    && (bytes[6] & 0xFF) == 0x1A
                    && (bytes[7] & 0xFF) == 0x0A;
            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R'
                    && bytes[1] == 'I'
                    && bytes[2] == 'F'
                    && bytes[3] == 'F'
                    && bytes[8] == 'W'
                    && bytes[9] == 'E'
                    && bytes[10] == 'B'
                    && bytes[11] == 'P';
            default -> false;
        };
    }

    public record ValidatedFlyerImage(byte[] bytes, String mimeType) {
    }
}
