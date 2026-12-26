package com.ayuvexa.backend.member;

import com.ayuvexa.backend.auth.Restrictions;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** Only the columns sign-in needs. Read-only until phase 2 maps the rest and adds joining. */
@Entity
@Table(name = "members")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

	@Id
	private Long id;

	private String code;

	private String name;

	private String email;

	private boolean blockLogin;

	private boolean blockPayout;

	private boolean blockWithdrawal;

	public Restrictions restrictions() {
		return new Restrictions(blockLogin, blockPayout, blockWithdrawal);
	}

}
