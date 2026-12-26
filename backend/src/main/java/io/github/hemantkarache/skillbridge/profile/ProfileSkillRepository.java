package io.github.hemantkarache.skillbridge.profile;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProfileSkillRepository extends JpaRepository<ProfileSkill, ProfileSkillId> {

	@Query("select s from ProfileSkill s where s.id.studentId = :studentId order by s.id.skillKey")
	List<ProfileSkill> findAllByStudentId(@Param("studentId") Long studentId);
}
