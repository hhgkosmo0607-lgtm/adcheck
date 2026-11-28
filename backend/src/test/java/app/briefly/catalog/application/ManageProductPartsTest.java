package app.briefly.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import app.briefly.catalog.application.port.BrandStore;
import app.briefly.catalog.application.port.PhotoFiles;
import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.domain.Asset;
import app.briefly.catalog.domain.BrandFact;
import app.briefly.catalog.domain.Product;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.ConflictException;
import app.briefly.shared.domain.error.NotFoundException;

/** 나눈 특징·사진 유스케이스의 소유권 검사와 저장 순서를 확인한다. */
class ManageProductPartsTest {
    final ProductStore products = mock(ProductStore.class);
    final BrandStore brands = mock(BrandStore.class);
    final PhotoFiles files = mock(PhotoFiles.class);
    final UserId user = new UserId(new UUID(0, 1));
    final UUID id = new UUID(0, 2);
    final UUID photoId = new UUID(0, 3);
    final ManageProductPhotos photos = new ManageProductPhotos(products, brands, files, null, null);
    final ManageProductFacts facts = new ManageProductFacts(products, null);

    @Test void factsUseOwnedProductAndKeepInputCleanup() {
        var product = mock(Product.class);
        when(products.find(user, id)).thenReturn(Optional.of(product));
        facts.addFact(user, id, new ManageProducts.FactInput(" 특징 ", "  "));
        // 출처를 보내지 않으면 직접 입력한 확정 사실로 저장한다
        verify(products).addFact(user, product, BrandFact.confirmedDraft("특징", null, null), null);
        when(products.find(user, id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> facts.addFact(user, id, new ManageProducts.FactInput("특징", null)))
                .isInstanceOf(NotFoundException.class);
        verify(products, times(2)).find(user, id);
        verifyNoMoreInteractions(products);
    }

    @Test void photoDeletionChecksProductOwnershipBeforeStorage() {
        var asset = mock(Asset.class);
        when(asset.productId()).thenReturn(new UUID(0, 9));
        when(brands.asset(user, photoId)).thenReturn(Optional.of(asset));
        assertThatThrownBy(() -> photos.deletePhoto(user, id, photoId)).isInstanceOf(NotFoundException.class);
        verify(brands, never()).deleteAsset(any(), any());
        verifyNoInteractions(files);
        when(asset.productId()).thenReturn(id);
        when(asset.storagePath()).thenReturn("products/photo.png");
        photos.deletePhoto(user, id, photoId);
        var order = inOrder(brands, files);
        order.verify(brands).deleteAsset(user, photoId);
        order.verify(files).delete("products/photo.png");
        order.verify(files).delete("products/photo.png.cutout.png");
    }

    @Test void missingCutoutDoesNotFailPhotoDeletion() {
        var asset = mock(Asset.class);
        when(asset.productId()).thenReturn(id);
        when(asset.storagePath()).thenReturn("products/photo.png");
        when(brands.asset(user, photoId)).thenReturn(Optional.of(asset));
        doThrow(new IllegalStateException("없는 파일")).when(files).delete("products/photo.png.cutout.png");
        photos.deletePhoto(user, id, photoId);
        verify(files).delete("products/photo.png");
    }

    @Test void photoImportNeedsOwnershipConfirmationBeforeFetching() {
        assertThatThrownBy(() -> photos.photoCandidates(user, id, new ManageProducts.CandidateInput(false)))
                .isInstanceOf(BadRequestException.class).hasMessage("내가 판매하는 상품의 사진만 가져올 수 있어요. 확인에 체크해주세요");
        assertThatThrownBy(() -> photos.importPhotos(user, id, new ManageProducts.ImportInput(false, List.of())))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(products, brands, files);
    }

    @Test void confirmedFactCanBeEditedUnlessItClashesAndRetiredFactCannot() {
        when(products.find(user, id)).thenReturn(Optional.of(mock(Product.class)));
        var weight = new BrandFact(new UUID(0, 10), "fact_01", "무게 320g", null);
        var warmth = new BrandFact(new UUID(0, 11), "fact_02", "보온 12시간", null);
        var old = new BrandFact(new UUID(0, 12), "fact_03", "무게 300g", null).retire(weight.id());
        when(products.facts(user, id)).thenReturn(List.of(weight, warmth, old));
        when(products.updateFact(any(), any(), any(), any(), any())).thenReturn(true);

        // 확정 사실의 값 고치기
        facts.updateFact(user, id, weight.id(), new ManageProducts.FactInput(" 무게 350g ", "실측"));
        verify(products).updateFact(user, id, weight.id(), "무게 350g", "실측");
        // 다른 확정 사실과 같은 대상인데 값이 달라지면 막는다
        assertThatThrownBy(() -> facts.updateFact(user, id, weight.id(), new ManageProducts.FactInput("보온 24시간", null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("보온 12시간");
        // 이전 값은 고치지 않는다
        assertThatThrownBy(() -> facts.updateFact(user, id, old.id(), new ManageProducts.FactInput("무게 310g", null)))
                .isInstanceOf(ConflictException.class);
        verify(products, times(1)).updateFact(any(), any(), any(), any(), any());
    }
}
