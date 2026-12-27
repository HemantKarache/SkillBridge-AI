// Fixed reference example from section 6 of the SRS. These are sample results,
// separate from the user's draft and from any future API responses.
export const job = {
  role: 'Java full-stack internship',
  minutes: 120,
  matched: ['Java', 'SQL', 'Git'],
  missing: ['REST APIs', 'Spring Boot', 'React'],
  preferred: ['Docker'],
};

export const days = [
  {
    date: 'Wed, 23 Dec',
    exercises: [
      { title: 'Review HTTP and REST', skill: 'REST APIs', done: true,
        check: 'Explain the request method, response body and status code.' },
      { title: 'Build a Spring Boot endpoint', skill: 'Spring Boot', done: true,
        check: 'Send a GET request and check that it returns a JSON list of skills.' },
    ],
  },
  {
    date: 'Thu, 24 Dec',
    exercises: [
      { title: 'Handle an unknown skill', skill: 'Spring Boot',
        check: 'Request a skill that does not exist. The endpoint should return HTTP 404.' },
      { title: 'Display skills in React', skill: 'React',
        check: 'Check that the page shows every skill returned by the endpoint.' },
    ],
  },
  {
    date: 'Fri, 25 Dec',
    exercises: [
      { title: 'Handle an error in React', skill: 'React',
        check: 'Simulate a failed request. Show an error message and a working retry button.' },
    ],
  },
];

export const today = days[1];
