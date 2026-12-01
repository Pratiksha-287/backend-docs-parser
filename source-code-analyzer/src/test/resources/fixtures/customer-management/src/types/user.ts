interface User {
	id: number;
	name: string;
}

export function updateUser(
	{ id, name }: User,
	options = {},
	...extra: string[]
): Promise<User> {
	return Promise.resolve({ id, name, ...options });
}

export class UserStore {
	private users: User[] = [];

	constructor(private readonly limit: number = 10) {}

	add(user: User): void {
		if (this.users.length >= this.limit) {
			throw new Error('limit reached');
		}

		this.users.push(user);
	}
}
