package com.example.lifecycle.repository;

import com.example.lifecycle.domain.entity.Payment;
import com.example.lifecycle.domain.entity.PaymentStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

/**
 * Доступ к платежам через Spring Data JPA.
 *
 * <ul>
 *     <li>реализации в коде нет: Spring Data при старте создаёт её сама — proxy, который реализует этот интерфейс;</li>
 *     <li>proxy создаёт {@code JpaRepositoryFactoryBean}, а не {@code BeanPostProcessor}; поэтому класс bean
 *     {@code paymentRepository} в выводе {@code [proxy]} — {@code jdk.proxy...}, а не CGLIB, а target —
 *     {@code SimpleJpaRepository};</li>
     *     <li>{@code BeanPostProcessor.postProcessBeforeInitialization()} и
     *     {@code BeanPostProcessor.postProcessAfterInitialization()} проходит сам {@code JpaRepositoryFactoryBean};
     *     готовый proxy из {@code JpaRepositoryFactoryBean.getObject()} получает только
     *     {@code BeanPostProcessor.postProcessAfterInitialization()};</li>
 *     <li>в этой фазе {@code PersistenceExceptionTranslationPostProcessor.postProcessAfterInitialization()}
 *     не оборачивает proxy второй раз, а добавляет свой advisor в уже готовый proxy;</li>
     *     <li>{@link CrudRepository} даёт готовые методы {@code CrudRepository.findById()},
     *     {@code CrudRepository.findAll()}, {@code CrudRepository.save()},
     *     {@code CrudRepository.deleteById()} и другие;</li>
 *     <li>методы {@code CrudRepository} уже транзакционные: на {@code SimpleJpaRepository} стоит
 *     {@code @Transactional(readOnly = true)}.</li>
 * </ul>
 */
public interface PaymentRepository extends CrudRepository<Payment, Long> {

    /**
     * Derived query (запрос, выведенный из имени метода): платежи счёта, новые сверху.
     *
     * <ul>
     *     <li>Spring Data разбирает имя метода: {@code findBy} — выборка, {@code AccountId} — условие по полю
     *     {@code accountId}, {@code OrderByCreatedAtDesc} — сортировка по {@code createdAt} по убыванию;</li>
     *     <li>запрос в консоли PostgreSQL для счёта {@code 1}:</li>
     * </ul>
     * <pre>{@code
     * select id, account_id, amount, created_at, purpose, status
     * from lifecycle_jfr.payments
     * where account_id = 1
     * order by created_at desc;
     * }</pre>
     * <ul>
     *     <li>запрос возвращает все платежи счёта в обратном хронологическом порядке;</li>
     *     <li>индекс {@code idx_payments_account_created} из миграции {@code V3} покрывает и условие, и сортировку.</li>
     * </ul>
     *
     * @param accountId номер счёта, например {@code 1}
     * @return платежи счёта, пустой список, если платежей нет
     */
    List<Payment> findByAccountIdOrderByCreatedAtDesc(long accountId);

    /**
     * Запрос {@code @Query} на JPQL: сумма платежей счёта в заданном состоянии.
     *
     * <ul>
     *     <li>JPQL пишется по именам класса и полей ({@code Payment}, {@code accountId}), а не по именам таблицы и колонок;</li>
     *     <li>Hibernate переводит его в SQL;</li>
     *     <li>запрос в консоли PostgreSQL для счёта {@code 1} и состояния {@code COMPLETED}:</li>
     * </ul>
     * <pre>{@code
     * select coalesce(sum(amount), 0)
     * from lifecycle_jfr.payments
     * where account_id = 1
     *   and status = 'COMPLETED';
     * }</pre>
     * <ul>
     *     <li>запрос возвращает одно число;</li>
     *     <li>{@code coalesce} превращает {@code null} в {@code 0}, если подходящих платежей нет.</li>
     * </ul>
     *
     * @param accountId номер счёта
     * @param status    состояние платежа, например {@code COMPLETED}
     * @return сумма, {@code 0}, если платежей нет
     */
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.accountId = :accountId and p.status = :status")
    BigDecimal sumAmountByAccountIdAndStatus(@Param("accountId") long accountId, @Param("status") PaymentStatus status);
}
