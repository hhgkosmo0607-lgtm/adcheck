package app.briefly.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import app.briefly.platform.storage.FileStorage;
import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/** 실제 DB·로컬 파일로 삭제 범위, 롤백, 사용자 분리와 비용 기록 보존을 확인한다. */
@IntegrationTest
class BrandAdDeleteTest extends ApiTest {
    @Autowired JdbcClient db;
    @MockitoSpyBean FileStorage storage;

    record Data(User user, UUID brand, UUID product, UUID request, UUID content, UUID job,
                List<String> paths) {}

    @Test
    void requestDeletesEveryVersionAndPublishedRecordsAfterCommit() throws Exception {
        User user = newUser();
        Data data = fixture(user);
        doAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(count("requests", "id", data.request())).isZero();
            return inv.callRealMethod();
        }).when(storage).deleteAll(anyString());
        call(user, delete("/api/requests/{id}", data.request())).andExpect(status().isNoContent());
        assertAdGone(data);
        assertThat(count("brands", "id", data.brand())).isEqualTo(1);
        assertThat(count("products", "id", data.product())).isEqualTo(1);
        assertThat(count("assets", "brand_id", data.brand())).isEqualTo(3);
        assertThat(storage.get(data.paths().get(0))).isNotEmpty();
        assertCostKept(data, false);
        for (String path : data.paths().subList(3, 5)) assertMissing(path);
    }

    @Test
    void brandDeletesAllKindsIncludingHiddenProductsButKeepsOtherBrand() throws Exception {
        User user = newUser();
        Data data = fixture(user), other = fixture(user);
        call(user, delete("/api/brands/{id}", data.brand())).andExpect(status().isNoContent());
        assertAdGone(data);
        for (String table : List.of("products", "assets", "brand_facts", "ig_accounts", "oauth_states", "examples")) {
            assertThat(count(table, "brand_id", data.brand())).as(table).isZero();
            assertThat(count(table, "brand_id", other.brand())).as("남은 " + table).isPositive();
        }
        assertThat(count("brands", "id", data.brand())).isZero();
        assertThat(count("brands", "id", other.brand())).isEqualTo(1);
        assertThat(count("requests", "id", other.request())).isEqualTo(1);
        assertThat(count("connection_events", "connection_id", data.brand())).isZero();
        assertThat(count("connection_events", "connection_id", other.brand())).isEqualTo(1);
        for (String path : data.paths()) assertMissing(path);
        assertMissing(data.paths().get(2) + ".cutout.png");
        for (String path : other.paths()) assertThat(storage.get(path)).isNotEmpty();
        assertCostKept(data, true);
    }

    @Test
    void anotherUserAndUnknownIdsReturn404WithoutDeletingFiles() throws Exception {
        Data data = fixture(newUser());
        User other = newUser();
        for (String kind : List.of("brands", "requests")) {
            UUID id = kind.equals("brands") ? data.brand() : data.request();
            call(other, delete("/api/" + kind + "/{id}", id)).andExpect(status().isNotFound());
            call(data.user(), delete("/api/" + kind + "/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
        }
        verify(storage, never()).deleteAll(anyString());
        assertThat(count("requests", "id", data.request())).isEqualTo(1);
    }

    static Stream<Arguments> activeJobs() {
        return Stream.of("brands", "requests").flatMap(target ->
            Stream.of("GENERATE", "PUBLISH").flatMap(kind ->
                Stream.of("QUEUED", "RUNNING").map(state -> Arguments.of(target, kind, state))));
    }

    @ParameterizedTest
    @MethodSource("activeJobs")
    void activeJobBlocksDeletionEvenWithNewerCompletedJob(String target, String kind, String state) throws Exception {
        Data data = fixture(newUser());
        db.sql("update jobs set kind = :kind, status = :status where id = :id")
                .param("kind", kind).param("status", state).param("id", data.job()).update();
        db.sql("insert into jobs(user_id, request_id, kind, status) values (:u, :r, :k, 'DONE')")
                .param("u", data.user().id()).param("r", data.request()).param("k", kind).update();
        call(data.user(), delete("/api/" + target + "/{id}", target.equals("brands") ? data.brand() : data.request()))
                .andExpect(status().isConflict());
        assertThat(count("contents", "request_id", data.request())).isEqualTo(2);
        assertThat(count("brands", "id", data.brand())).isEqualTo(1);
        verify(storage, never()).deleteAll(anyString());
    }

    @Test
    void queuedPostOnOlderVersionBlocksDeletion() throws Exception {
        Data data = fixture(newUser());
        db.sql("update posts set status = 'QUEUED' where content_id = :id").param("id", data.content()).update();
        call(data.user(), delete("/api/requests/{id}", data.request())).andExpect(status().isConflict());
        verify(storage, never()).deleteAll(anyString());
    }

    @Test
    void brandRollsBackEarlierRequestWhenAnotherRequestIsBusy() throws Exception {
        Data data = fixture(newUser());
        UUID next = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        db.sql("insert into requests(id, user_id, brand_id, raw_text, status) values (:id, :u, :b, '', 'SUBMITTED')")
                .param("id", next).param("u", data.user().id()).param("b", data.brand()).update();
        db.sql("insert into jobs(user_id, request_id, kind, status) values (:u, :r, 'GENERATE', 'RUNNING')")
                .param("u", data.user().id()).param("r", next).update();
        call(data.user(), delete("/api/brands/{id}", data.brand())).andExpect(status().isConflict());
        assertThat(count("contents", "request_id", data.request())).isEqualTo(2);
        assertThat(count("credit_ledger", "job_id", data.job())).isEqualTo(1);
        assertThat(count("ai_usage", "request_id", data.request())).isEqualTo(1);
        verify(storage, never()).deleteAll(anyString());
    }

    @Test
    void storageFailureStillSucceedsAndContinuesOtherFolders() throws Exception {
        Data data = fixture(newUser());
        String prefix = data.user().id() + "/brands/" + data.brand() + "/";
        doThrow(new IllegalStateException("저장소 장애")).when(storage).deleteAll(prefix);
        call(data.user(), delete("/api/brands/{id}", data.brand())).andExpect(status().isNoContent());
        assertAdGone(data);
        assertThat(count("brands", "id", data.brand())).isZero();
        verify(storage).deleteAll(data.user().id() + "/products/" + data.product() + "/");
        for (String path : data.paths().subList(2, 5)) assertMissing(path);
    }

    private Data fixture(User user) throws Exception {
        UUID brand = UUID.fromString(createBrand(user, "삭제 시험"));
        UUID product = UUID.randomUUID(), request = UUID.randomUUID(), first = UUID.randomUUID(), second = UUID.randomUUID(), job = UUID.randomUUID();
        var vars = Map.of("u", user.id(), "b", brand, "p", product, "r", request, "c", first, "j", job);
        db.sql("insert into products(id,user_id,brand_id,name,hidden_at) values(:p,:u,:b,'숨긴 제품',now())").params(vars).update();
        db.sql("insert into brand_facts(user_id,brand_id,product_id,code,content) values(:u,:b,:p,'fact_01','특징')").params(vars).update();
        db.sql("insert into requests(id,user_id,brand_id,product_id,raw_text,status) values(:r,:u,:b,:p,'요청','SUBMITTED')").params(vars).update();
        db.sql("insert into jobs(id,user_id,request_id,kind,status) values(:j,:u,:r,'GENERATE','DONE')").params(vars).update();
        db.sql("insert into contents(id,user_id,request_id,version) values(:c,:u,:r,1)").params(vars).update();
        db.sql("insert into contents(id,user_id,request_id,version) values(:second,:u,:r,2)").params(vars).param("second", second).update();
        db.sql("insert into reviews(user_id,content_id,round,passed) values(:u,:c,1,true)").params(vars).update();
        db.sql("insert into approvals(user_id,content_id,token_hash,expires_at,status) values(:u,:c,:token,now(),'APPROVED')")
                .params(vars).param("token", UUID.randomUUID().toString()).update();
        db.sql("insert into ig_accounts(id,user_id,brand_id,ig_user_id,username,status) values(:b,:u,:b,'test','test','CONNECTED')").params(vars).update();
        db.sql("insert into posts(user_id,content_id,ig_account_id,status,ig_media_id) values(:u,:c,:b,'PUBLISHED','published')").params(vars).update();
        db.sql("insert into examples(user_id,brand_id,template,content_id,copy) values(:u,:b,'PRODUCT_INTRO',:c,'{}')").params(vars).update();
        db.sql("insert into oauth_states(state,user_id,brand_id,provider) values(:state,:u,:b,'INSTAGRAM')").params(vars).param("state", UUID.randomUUID().toString()).update();
        db.sql("insert into connection_events(user_id,provider,connection_id,event) values(:u,'INSTAGRAM',:b,'CONNECTED')").params(vars).update();
        db.sql("insert into credit_ledger(user_id,delta,reason,job_id) values(:u,-1,'GENERATE',:j)").params(vars).update();
        db.sql("insert into ai_usage(user_id,request_id,content_id,product_id,stage,model,duration_ms,outcome,cost_usd) values(:u,:r,:c,:p,'COPY','test',1,'SUCCEEDED',0.1)").params(vars).update();
        String base = user.id().toString();
        var paths = List.of(base + "/brands/" + brand + "/logo/logo.png", base + "/brands/" + brand + "/topics/photo.jpg",
                base + "/products/" + product + "/photos/photo.jpg", base + "/contents/" + first + "/card-01.jpg", base + "/contents/" + second + "/card-01.jpg");
        for (int i = 0; i < 3; i++) {
            db.sql("insert into assets(user_id,brand_id,product_id,kind,storage_path,content_type) values(:u,:b,:product,:kind,:path,'image/jpeg')")
                    .params(vars).param("product", i == 2 ? product : null).param("kind", i == 0 ? "LOGO" : "SCENE").param("path", paths.get(i)).update();
        }
        for (String path : paths) storage.put(path, new byte[] { 1, 2 }, "image/jpeg");
        // 누끼본처럼 DB에 별도 줄이 없는 파생 파일도 제품 폴더와 함께 지워진다.
        storage.put(paths.get(2) + ".cutout.png", new byte[] { 3 }, "image/png");
        for (int i = 0; i < 2; i++) db.sql("update contents set card_paths = cast(:paths as jsonb) where id = :id")
                .param("paths", mapper.writeValueAsString(List.of(paths.get(i + 3)))).param("id", i == 0 ? first : second).update();
        return new Data(user, brand, product, request, first, job, paths);
    }

    private void assertAdGone(Data data) {
        assertThat(count("requests", "id", data.request())).isZero();
        assertThat(count("contents", "request_id", data.request())).isZero();
        // 끝난 작업은 하루 한도 계산 때문에 요청 연결만 비우고 남는다
        assertThat(count("jobs", "request_id", data.request())).isZero();
        assertThat(count("jobs", "id", data.job())).isEqualTo(1);
        for (String table : List.of("reviews", "approvals", "posts", "examples")) assertThat(count(table, "content_id", data.content())).as(table).isZero();
        assertThat(count("credit_ledger", "job_id", data.job())).isEqualTo(1);
    }

    private void assertCostKept(Data data, boolean productDeleted) {
        var row = db.sql("select request_id,content_id,product_id,cost_usd from ai_usage where user_id = :u and model = 'test' and (product_id = :p or product_id is null)")
                .param("u", data.user().id()).param("p", data.product()).query().singleRow();
        assertThat(row.get("request_id")).isNull();
        assertThat(row.get("content_id")).isNull();
        assertThat(row.get("product_id")).isEqualTo(productDeleted ? null : data.product());
        assertThat(row.get("cost_usd").toString()).isEqualTo("0.1");
    }

    private int count(String table, String column, UUID id) {
        return db.sql("select count(*) from " + table + " where " + column + " = :id").param("id", id).query(Integer.class).single();
    }

    private void assertMissing(String path) {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> storage.get(path)).isInstanceOf(RuntimeException.class);
    }
}
