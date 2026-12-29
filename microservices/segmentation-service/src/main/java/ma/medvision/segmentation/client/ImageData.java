package ma.medvision.segmentation.client;

import java.util.Arrays;
import java.util.Objects;

/** Image lue dans exam-image-service. equals/hashCode/toString comparent le contenu du tableau. */
public record ImageData(String dataset, String contentType, byte[] bytes) {

    @Override
    public boolean equals(Object o) {
        return o instanceof ImageData autre
                && Objects.equals(dataset, autre.dataset)
                && Objects.equals(contentType, autre.contentType)
                && Arrays.equals(bytes, autre.bytes);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(dataset, contentType) + Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "ImageData[dataset=" + dataset + ", contentType=" + contentType
                + ", bytes=" + (bytes == null ? 0 : bytes.length) + " octets]";
    }
}
