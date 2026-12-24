package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PhotoSourceTest {
    @Test
    public void rotationInterleavesAllFiveCategories() {
        List<PhotoSource.Photo> photos = PhotoSource.rotation();
        assertTrue(photos.size() >= 15);
        Set<String> firstFive = new HashSet<>();
        for (int i = 0; i < 5; i++) firstFive.add(photos.get(i).category);
        assertEquals(5, firstFive.size());
        assertTrue(firstFive.contains("Mountains"));
        assertTrue(firstFive.contains("Forest"));
        assertTrue(firstFive.contains("Ocean"));
        assertTrue(firstFive.contains("Space"));
        assertTrue(firstFive.contains("City"));
        // The sixth photo starts the next round.
        assertEquals(photos.get(0).category, photos.get(5).category);
    }

    @Test
    public void urlsAreUnsplashHttps() {
        for (PhotoSource.Photo photo : PhotoSource.rotation()) {
            assertTrue(photo.url.startsWith("https://images.unsplash.com/photo-"));
        }
    }
}
